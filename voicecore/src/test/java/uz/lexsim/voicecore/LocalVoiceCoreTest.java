package uz.lexsim.voicecore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowAudioRecord;
import org.robolectric.shadows.ShadowTextToSpeech;

/** Порядок событий целиком: микрофон, движок, ответ и остановка. Модели и звук заменены. */
@RunWith(RobolectricTestRunner.class)
public class LocalVoiceCoreTest {
    private final Application app = RuntimeEnvironment.getApplication();
    private final List<String> events = new ArrayList<>();
    private LocalVoiceCore core;
    private FakeEngine engine;

    @Before
    public void setUp() {
        core = new LocalVoiceCore(app);
        engine = new FakeEngine();
        core.router().use(VoiceLanguage.RU, engine);
        core.setLanguage(VoiceLanguage.RU);
    }

    @After
    public void tearDown() {
        core.release();
        ShadowAudioRecord.clearSource();
    }

    private void await(BooleanSupplier done) throws InterruptedException {
        for (int i = 0; i < 500 && !done.getAsBoolean(); i++) {
            Thread.sleep(10);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue(events.toString(), done.getAsBoolean());
    }

    private void allowMicrophone(int speechFrames) {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO);
        Voice voice = new Voice(speechFrames);
        ShadowAudioRecord.setSourceProvider(record -> voice);
    }

    @Test
    public void listeningNeedsPermission() {
        core.listen(listener());
        assertEquals(List.of("NO_MICROPHONE_PERMISSION"), events);
    }

    @Test
    public void spokenQuestionBecomesText() throws InterruptedException {
        allowMicrophone(150);
        core.listen(listener());
        await(() -> events.contains("result:вопрос"));
        assertEquals(List.of("listening", "processing", "result:вопрос"), events);
        assertTrue(engine.samples > VoiceConfig.SAMPLE_RATE * 3);
    }

    @Test
    public void silenceIsReportedAsNoSpeech() throws InterruptedException {
        allowMicrophone(0);
        core.listen(listener());
        await(() -> events.contains("NO_SPEECH"));
        assertEquals(List.of("listening", "NO_SPEECH"), events);
        assertTrue(engine.cancelled);
    }

    @Test
    public void doneButtonEndsTheQuestionEarly() throws InterruptedException {
        allowMicrophone(Integer.MAX_VALUE);
        core.listen(listener());
        await(() -> events.contains("listening"));
        Thread.sleep(50);
        core.finishListening();
        await(() -> events.contains("result:вопрос"));
    }

    @Test
    public void stoppedQuestionStaysSilent() throws InterruptedException {
        allowMicrophone(Integer.MAX_VALUE);
        core.listen(listener());
        await(() -> events.contains("listening"));
        core.stop();
        events.clear();
        Thread.sleep(200);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of(), events);
        assertTrue(engine.cancelled);
    }

    @Test
    public void replyIsSpokenToTheEnd() {
        core.speak("Ответ. ".repeat(200), speaker());
        connect();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of("started", "finished"), events);
    }

    @Test
    public void stopSilencesTheReply() {
        core.speak("Ответ. ".repeat(200), speaker());
        TextToSpeech voice = connect();
        while (events.isEmpty()) shadowOf(Looper.getMainLooper()).runOneTask();
        core.stop();
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(shadowOf(voice).isStopped());
        assertEquals(List.of("started"), events);
    }

    @Test
    public void missingVoiceIsReported() throws InterruptedException {
        core.speak("Savol", speaker());
        ShadowTextToSpeech shadow = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance());
        shadow.getOnInitListener().onInit(TextToSpeech.ERROR);
        await(() -> events.contains("failed"));
    }

    private TextToSpeech connect() {
        TextToSpeech voice = ShadowTextToSpeech.getLastTextToSpeechInstance();
        ShadowTextToSpeech.addLanguageAvailability(java.util.Locale.forLanguageTag("ru"));
        shadowOf(voice).getOnInitListener().onInit(TextToSpeech.SUCCESS);
        return voice;
    }

    private VoiceCore.ListenCallback listener() {
        return new VoiceCore.ListenCallback() {
            @Override public void onListening() {
                events.add("listening");
            }

            @Override public void onLevel(float level) {
            }

            @Override public void onPartial(String text) {
                events.add("partial:" + text);
            }

            @Override public void onProcessing() {
                events.add("processing");
            }

            @Override public void onResult(RecognitionResult result) {
                events.add("result:" + result.text);
            }

            @Override public void onError(RecognitionError error) {
                events.add(error.name());
            }
        };
    }

    private VoiceCore.SpeakCallback speaker() {
        return new VoiceCore.SpeakCallback() {
            @Override public void onStarted() {
                events.add("started");
            }

            @Override public void onFinished() {
                events.add("finished");
            }

            @Override public void onFailed() {
                events.add("failed");
            }
        };
    }

    /** Полсекунды тишины, затем «речь» заданной длины, затем снова тишина. */
    private static final class Voice implements ShadowAudioRecord.AudioRecordSource {
        private final Random random = new Random(1);
        private final int speechFrames;
        private int frame;

        Voice(int speechFrames) {
            this.speechFrames = speechFrames;
        }

        @Override public int readInByteArray(byte[] audio, int offset, int size, boolean blocking) {
            boolean speech = frame >= 25 && frame - 25 < speechFrames;
            double loudness = speech ? 2_000 * (.35 + .65 * Math.abs(Math.sin(frame / 5.5))) : 15;
            frame++;
            for (int i = 0; i + 1 < size; i += 2) {
                int sample = (int) (random.nextGaussian() * loudness);
                audio[offset + i] = (byte) sample;
                audio[offset + i + 1] = (byte) (sample >> 8);
            }
            return size;
        }

        @Override public int readInDirectBuffer(ByteBuffer buffer, int size, boolean blocking) {
            throw new UnsupportedOperationException();
        }
    }

    private static final class FakeEngine implements RecognitionEngine {
        volatile int samples;
        volatile boolean cancelled;

        @Override public boolean supports(VoiceLanguage language) {
            return true;
        }

        @Override public boolean needsNetwork() {
            return false;
        }

        @Override public Session open(VoiceLanguage language, Listener listener) {
            return new Session() {
                @Override public void accept(short[] pcm, int count) {
                    samples += count;
                }

                @Override public void finish() {
                    listener.onFinal(new RecognitionResult("вопрос", language));
                }

                @Override public void cancel() {
                    cancelled = true;
                }
            };
        }
    }
}
