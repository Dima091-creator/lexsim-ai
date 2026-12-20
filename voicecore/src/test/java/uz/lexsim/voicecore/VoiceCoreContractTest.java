package uz.lexsim.voicecore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class VoiceCoreContractTest {

    @Test
    public void questionMayLastOneMinute() {
        assertEquals(60_000, VoiceConfig.MAX_QUESTION_MILLIS);
    }

    @Test
    public void voiceStopWorksOnlyInRussian() {
        assertTrue(VoiceConfig.supportsVoiceStop(VoiceLanguage.RU));
        assertFalse(VoiceConfig.supportsVoiceStop(VoiceLanguage.UZ));
        assertFalse(VoiceConfig.supportsVoiceStop(VoiceLanguage.EN));
    }

    @Test
    public void speakerCheckIsOff() {
        assertFalse(VoiceConfig.SPEAKER_CHECK_ENABLED);
    }

    @Test
    public void uzbekHotwordsIncludeOwnersList() {
        assertTrue(VoiceConfig.HOTWORDS_UZ.containsAll(List.of(
                "ish haqi", "ijara", "ajrashish", "aliment", "nafaqa", "pensiya",
                "iste'molchi", "mehnat shartnomasi", "ishdan bo'shatish")));
    }

    @Test
    public void uzbekCanMoveToServerWithoutTouchingRussian() {
        RecognitionEngine local = new FakeEngine(false);
        RecognitionEngine server = new FakeEngine(true);
        RecognitionRouter router = new RecognitionRouter();
        router.use(VoiceLanguage.RU, local);
        router.use(VoiceLanguage.UZ, local);

        router.use(VoiceLanguage.UZ, server);

        assertSame(server, router.engineFor(VoiceLanguage.UZ));
        assertSame(local, router.engineFor(VoiceLanguage.RU));
    }

    @Test
    public void unsupportedLanguageIsRejectedAndMissingOneIsNull() {
        RecognitionRouter router = new RecognitionRouter();
        assertThrows(IllegalArgumentException.class,
                () -> router.use(VoiceLanguage.EN, new FakeEngine(false)));
        assertNull(router.engineFor(VoiceLanguage.EN));
    }

    private static final class FakeEngine implements RecognitionEngine {
        private final boolean network;

        FakeEngine(boolean network) {
            this.network = network;
        }

        @Override
        public boolean supports(VoiceLanguage language) {
            return language != VoiceLanguage.EN;
        }

        @Override
        public boolean needsNetwork() {
            return network;
        }

        @Override
        public Session open(VoiceLanguage language, Listener listener) {
            throw new UnsupportedOperationException();
        }
    }
}
