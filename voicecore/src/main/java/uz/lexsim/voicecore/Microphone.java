package uz.lexsim.voicecore;

import android.annotation.SuppressLint;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.NoiseSuppressor;
import java.io.IOException;
import java.util.function.BooleanSupplier;

/** Микрофон 16 кГц с эхо- и шумоподавлением. Из ядра Sofi, без музыки и ожидания имени. */
final class Microphone implements Capture.Input {
    static final int RATE = 16000;
    static final int FRAME_MS = 20;
    static final int FRAME_BYTES = RATE * FRAME_MS / 1000 * 2;

    static final class Muted extends IOException {
        Muted() { super("Android is silencing this microphone session"); }
    }

    static final int NS = 1, AEC = 2, STANDARD = NS | AEC;
    private static final java.util.concurrent.Semaphore INPUT = new java.util.concurrent.Semaphore(1, true);
    private AudioRecord record;
    private boolean closed;
    private AcousticEchoCanceler echo;
    private NoiseSuppressor noise;
    private int frames;
    private final byte[] carry = new byte[FRAME_BYTES];
    private int carried;
    private int mutedChecks;
    private int zeroFrames;
    private volatile long mutedSince = -1;
    private AudioManager.AudioRecordingCallback recordingCallback;

    Microphone() throws IOException {
        this(STANDARD);
    }

    Microphone(int effects) throws IOException {
        this(effects, MediaRecorder.AudioSource.VOICE_RECOGNITION);
    }

    /** Разрешение проверяет {@link LocalVoiceCore}. Если его отзовут на ходу, запись закончится ошибкой. */
    @SuppressLint("MissingPermission")
    Microphone(int effects, int source) throws IOException {
        int channel = AudioFormat.CHANNEL_IN_MONO;
        int encoding = AudioFormat.ENCODING_PCM_16BIT;
        int minimum = AudioRecord.getMinBufferSize(RATE, channel, encoding);
        if (minimum < 1) throw new IOException("16 kHz mono recording is unavailable");
        try {
            if (!INPUT.tryAcquire(500, java.util.concurrent.TimeUnit.MILLISECONDS)) throw new Capture.Failure("Microphone busy");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Microphone acquisition interrupted", interrupted);
        }
        try {
            record = new AudioRecord(source, RATE, channel, encoding, Math.max(minimum, FRAME_BYTES * 75));
            if (record.getState() != AudioRecord.STATE_INITIALIZED) throw new Capture.Failure("Microphone did not initialize");
            configureEffects(effects);
            watchInput();
            try { record.startRecording(); }
            catch (IllegalStateException failed) {
                throw new Capture.Failure("AudioRecord start rejected");
            }
            if (record.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                throw new Capture.Failure("Microphone did not start");
            }
        } catch (IOException | RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    private void watchInput() {
        int session = record.getAudioSessionId();
        AudioManager.AudioRecordingCallback observer = new AudioManager.AudioRecordingCallback() {
            @Override public void onRecordingConfigChanged(java.util.List<AudioRecordingConfiguration> configurations) {
                for (AudioRecordingConfiguration config : configurations) {
                    if (config.getClientAudioSessionId() == session && config.isClientSilenced()) {
                        if (mutedSince < 0) mutedSince = android.os.SystemClock.elapsedRealtime();
                        return;
                    }
                }
                mutedSince = -1;
            }
        };
        try {
            record.registerAudioRecordingCallback(Runnable::run, observer);
            recordingCallback = observer;
        } catch (RuntimeException unavailable) { /* Poll on devices without the callback. */ }
    }

    private void configureEffects(int effects) {
        try {
            if (AcousticEchoCanceler.isAvailable()) echo = AcousticEchoCanceler.create(record.getAudioSessionId());
            if (echo != null) echo.setEnabled((effects & AEC) != 0);
        } catch (RuntimeException unavailable) {
            // На этом устройстве обработки звука нет: работаем без неё.
        }
        try {
            if (NoiseSuppressor.isAvailable()) noise = NoiseSuppressor.create(record.getAudioSessionId());
            if (noise != null) noise.setEnabled((effects & NS) != 0);
        } catch (RuntimeException unavailable) {
            // На этом устройстве обработки звука нет: работаем без неё.
        }
    }

    @Override public boolean readFrame(byte[] frame, BooleanSupplier cancelled) throws IOException {
        int offset = carried;
        if (offset != 0) {
            System.arraycopy(carry, 0, frame, 0, offset);
            carried = 0;
        }
        long lastProgress = android.os.SystemClock.elapsedRealtime();
        while (offset < frame.length) {
            if (cancelled.getAsBoolean()) {
                // A manual handoff can happen between two nonblocking reads.
                if (offset > 0 && frame.length == FRAME_BYTES) {
                    System.arraycopy(frame, 0, carry, 0, offset);
                    carried = offset;
                }
                return false;
            }
            int count = record.read(frame, offset, frame.length - offset, AudioRecord.READ_NON_BLOCKING);
            if (count < 0) throw new Capture.Failure("AudioRecord read failed: " + count);
            if (count == 0) {
                if (android.os.SystemClock.elapsedRealtime() - lastProgress >= 1200) {
                    checkInput();
                    throw new Capture.Failure("AudioRecord supplied no PCM for 1200 ms");
                }
                // A full 20 ms frame usually arrives in two polls; keep cancellation and stall detection bounded.
                android.os.SystemClock.sleep(10);
                continue;
            }
            offset += count;
            lastProgress = android.os.SystemClock.elapsedRealtime();
        }
        boolean empty=true;
        for (byte b:frame) if (b!=0) { empty=false; break; }
        if (empty) {
            if (++zeroFrames==150) inputStatus("zero_pcm");
        } else if (zeroFrames>0) {
            if (zeroFrames>=150) inputStatus("pcm_returned");
            zeroFrames=0;
        }
        if (frames++ % 10 == 0) checkInput();
        return true;
    }

    private void inputStatus(String event) {
        try {
            AudioDeviceInfo device=record.getRoutedDevice();
            android.util.Log.i("LexVoice","capture="+event+" source="+record.getAudioSource()+
                " session="+record.getAudioSessionId()+" state="+record.getRecordingState()+
                " route="+(device==null ? -1 : device.getType())+" aec="+enabled(echo)+" ns="+enabled(noise));
        } catch (RuntimeException ignored) {}
    }

    static boolean stalled(int state,int recording) {
        return state!=AudioRecord.STATE_INITIALIZED || recording!=AudioRecord.RECORDSTATE_RECORDING;
    }

    private void checkInput() throws IOException {
        if (stalled(record.getState(),record.getRecordingState())) {
            inputStatus("stopped");
            throw new Capture.Failure("AudioRecord stopped");
        }
        long since=mutedSince;
        if (since>=0 && android.os.SystemClock.elapsedRealtime()-since>=400) {
            inputStatus("client_silenced");
            throw new Muted();
        }
        // Some devices deliver full zero frames without a configuration callback.
        // Silence alone never triggers a restart. Confirm Android policy separately.
        if (frames == 1 || recordingCallback == null || zeroFrames>=50) {
            AudioRecordingConfiguration configuration;
            try { configuration = record.getActiveRecordingConfiguration(); }
            catch (RuntimeException unavailable) { return; }
            // A confirmed policy mute on the first frame must not announce readiness.
            mutedChecks = configuration != null && configuration.isClientSilenced() ? mutedChecks + 1 : 0;
            if (mutedChecks >= 3 || (frames == 1 && mutedChecks != 0)) { inputStatus("policy_silenced"); throw new Muted(); }
        } else mutedChecks=0;
    }

    boolean echoEnabled() { return enabled(echo); }

    private static boolean enabled(AudioEffect effect) {
        try { return effect != null && effect.getEnabled(); }
        catch (RuntimeException unavailable) { return false; }
    }

    private static void release(AudioEffect effect) {
        if (effect != null) try { effect.release(); } catch (RuntimeException ignored) { }
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        try {
            if (record != null) {
                if (recordingCallback != null) {
                    try { record.unregisterAudioRecordingCallback(recordingCallback); } catch (RuntimeException ignored) { }
                }
                try {
                    if (record.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) record.stop();
                } catch (RuntimeException ignored) { }
                release(echo);
                release(noise);
                record.release();
            }
        } finally { INPUT.release(); }
    }
}
