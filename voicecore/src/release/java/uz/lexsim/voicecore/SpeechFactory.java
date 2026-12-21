package uz.lexsim.voicecore;

import android.content.Context;

final class SpeechFactory {
    static SpeechEngine create(Context app) {
        return new SystemSpeech(app);
    }
}
