package uz.lexsim.voicecore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class CloudEngineTest {
    private final BlockingQueue<String> events = new LinkedBlockingQueue<>();
    private final Local local = new Local();

    private final RecognitionEngine.Listener listener = new RecognitionEngine.Listener() {
        @Override public void onPartial(String text) {
            events.add("partial " + text);
        }

        @Override public void onFinal(RecognitionResult result) {
            events.add("final " + result.text);
        }

        @Override public void onError(RecognitionError error) {
            events.add("error " + error);
        }
    };

    @Test public void cloudTextWinsAndPartialsComeFromThePhone() throws Exception {
        ask(cloud(true, (pcm, language) -> pcm.length == 4 ? " ishdan boʻshatishdi " : "wrong"), VoiceLanguage.UZ);
        assertEquals("partial local", next());
        assertEquals("final ishdan boʻshatishdi", next());
        assertTrue(local.cancelled);
    }

    @Test public void failedCloudFallsBackToThePhone() throws Exception {
        ask(cloud(true, (pcm, language) -> {
            throw new IOException("HTTP 429");
        }), VoiceLanguage.RU);
        assertEquals("partial local", next());
        assertEquals("final local", next());
    }

    @Test public void slowAndEmptyCloudFallBackToo() throws Exception {
        ask(cloud(true, (pcm, language) -> ""), VoiceLanguage.RU);
        next();
        assertEquals("final local", next());
        ask(cloud(true, (pcm, language) -> {
            try {
                Thread.sleep(5_000);
            } catch (InterruptedException stopped) {
                throw new IOException(stopped);
            }
            return "late";
        }), VoiceLanguage.RU);
        next();
        assertEquals("final local", next());
    }

    @Test public void offlineUsesOnlyThePhone() throws Exception {
        ask(cloud(false, (pcm, language) -> "never"), VoiceLanguage.RU);
        next();
        assertEquals("final local", next());
    }

    @Test public void brokenPhoneModelMattersOnlyWithoutCloud() throws Exception {
        local.broken = true;
        ask(cloud(true, (pcm, language) -> "cloud"), VoiceLanguage.RU);
        assertEquals("final cloud", next());
        ask(cloud(true, (pcm, language) -> ""), VoiceLanguage.RU);
        assertEquals("error ENGINE_FAILED", next());
    }

    @Test public void cancelledQuestionStaysSilent() throws Exception {
        RecognitionEngine.Session session = engine(cloud(true, (pcm, language) -> "late")).open(VoiceLanguage.RU, listener);
        session.cancel();
        session.finish();
        assertEquals(null, events.poll(300, TimeUnit.MILLISECONDS));
    }

    private interface Answer {
        String of(short[] pcm, VoiceLanguage language) throws IOException;
    }

    private static CloudEngine.Transcriber cloud(boolean available, Answer answer) {
        return new CloudEngine.Transcriber() {
            @Override public boolean available(VoiceLanguage language) {
                return available;
            }

            @Override public String transcribe(short[] pcm, VoiceLanguage language) throws IOException {
                return answer.of(pcm, language);
            }
        };
    }

    private CloudEngine engine(CloudEngine.Transcriber cloud) {
        return new CloudEngine(cloud, local, 400);
    }

    private void ask(CloudEngine.Transcriber cloud, VoiceLanguage language) {
        RecognitionEngine.Session session = engine(cloud).open(language, listener);
        session.accept(new short[] {1, 2, 9}, 2);
        session.accept(new short[] {3, 4}, 2);
        session.finish();
    }

    private String next() throws InterruptedException {
        return events.poll(3, TimeUnit.SECONDS);
    }

    private static final class Local implements RecognitionEngine {
        boolean broken;
        volatile boolean cancelled;

        @Override public boolean supports(VoiceLanguage language) {
            return true;
        }

        @Override public boolean needsNetwork() {
            return false;
        }

        @Override public Session open(VoiceLanguage language, Listener listener) {
            cancelled = false;
            return new Session() {
                private boolean spoke;

                @Override public void accept(short[] pcm, int count) {
                    if (broken) listener.onError(RecognitionError.ENGINE_FAILED);
                    else if (!spoke) listener.onPartial("local");
                    spoke = true;
                }

                @Override public void finish() {
                    listener.onFinal(new RecognitionResult("local", language));
                }

                @Override public void cancel() {
                    cancelled = true;
                }
            };
        }
    }
}
