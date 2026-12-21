package uz.lexsim.voicecore;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

final class SpeechFactory {
    static SpeechEngine create(Context app) {
        return new UzbekSpeech(app);
    }
}

/** Local MMS voice for the non-commercial demo. Only the worker owns the session and track. */
final class UzbekSpeech implements SpeechEngine {
    private final Context app;
    private final SystemSpeech system;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile int turn;
    private OrtSession session;
    private JSONObject vocab;

    UzbekSpeech(Context app) {
        this.app = app;
        system = new SystemSpeech(app);
    }

    @Override public boolean supports(VoiceLanguage language) { return system.supports(language); }
    @Override public void stop() { turn++; system.stop(); }
    @Override public void release() {
        stop();
        system.release();
        worker.execute(() -> {
            try { if (session != null) session.close(); }
            catch (Exception e) { Log.w("LexSimUZ", "Session close failed", e); }
        });
        worker.shutdown();
    }

    @Override public void speak(String text, VoiceLanguage language, Listener listener) {
        stop();
        if (language != VoiceLanguage.UZ) {
            system.speak(text, language, listener);
            return;
        }
        int token = turn;
        worker.execute(() -> {
            if (token != turn) return;
            AudioTrack track = null;
            boolean started = false;
            try {
                String plain = SpeechText.prepare(text, language);
                for (String sentence : plain.split("[.?!;:\\n]+")) {
                    String rest = UzbekSpeechText.normalize(sentence);
                    while (!rest.isEmpty() && token == turn) {
                        int end = rest.length();
                        if (end > 125) {
                            end = rest.lastIndexOf(' ', 125);
                            if (end < 1) end = 125;
                        }
                        float[] samples = synthesize(rest.substring(0, end));
                        rest = rest.substring(end).trim();
                        if (token != turn) return;
                        if (track == null) {
                            track = new AudioTrack.Builder()
                                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                                .setAudioFormat(new AudioFormat.Builder().setSampleRate(16000)
                                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                                .setBufferSizeInBytes(16000).build();
                            track.play();
                        }
                        int offset = 0;
                        while (offset < samples.length && token == turn) {
                            int count = track.write(samples, offset, Math.min(1600, samples.length - offset), AudioTrack.WRITE_NON_BLOCKING);
                            if (count < 0) throw new IllegalStateException("AudioTrack error " + count);
                            if (count == 0) Thread.sleep(10);
                            offset += count;
                            if (!started && offset > 0) {
                                started = true;
                                Log.i("LexSimUZ", "Uzbek playback started, frames=" + samples.length);
                                main.post(() -> { if (token == turn) listener.onStarted(); });
                            }
                        }
                    }
                    if (token != turn) return;
                }
                if (track != null) {
                    track.stop();
                    Thread.sleep(300);
                    Log.i("LexSimUZ", "Uzbek playback complete");
                }
                main.post(() -> { if (token == turn) listener.onFinished(); });
            } catch (Exception | LinkageError e) {
                Log.w("LexSimUZ", "Local synthesis failed", e);
                boolean partial = started;
                main.post(() -> {
                    if (token != turn) return;
                    if (partial) listener.onFailed();
                    else system.speak(text, language, listener);
                });
            } finally {
                if (track != null) track.release();
            }
        });
    }

    private float[] synthesize(String text) throws Exception {
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        if (session == null) {
            try (InputStream dict = app.getAssets().open("uzvoice/vocab.json");
                 android.content.res.AssetFileDescriptor model = app.getAssets().openFd("uzvoice/model.onnx");
                 java.io.FileInputStream stream = model.createInputStream();
                 OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
                vocab = new JSONObject(new java.util.Scanner(dict, "UTF-8").useDelimiter("\\A").next());
                options.setIntraOpNumThreads(3);
                session = env.createSession(stream.getChannel().map(java.nio.channels.FileChannel.MapMode.READ_ONLY,
                    model.getStartOffset(), model.getLength()), options);
            }
        }
        long[][] ids = new long[1][2 * text.length() + 1];
        for (int i = 0; i < text.length(); i++) ids[0][2*i+1] = vocab.getInt(String.valueOf(text.charAt(i)));
        long[][] mask = new long[1][ids[0].length];
        Arrays.fill(mask[0], 1L);
        try (OnnxTensor input = OnnxTensor.createTensor(env, ids);
             OnnxTensor attention = OnnxTensor.createTensor(env, mask);
             OrtSession.Result out = session.run(Map.of("input_ids", input, "attention_mask", attention), Set.of("waveform"))) {
            return ((float[][])out.get(0).getValue())[0];
        }
    }
}
