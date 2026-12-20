package uz.lexsim.voicecore;

/** Стоит на месте модели в лёгкой сборке: без сервера честно сообщает, что нужна сеть. */
final class NoModelEngine implements RecognitionEngine {
    @Override public boolean supports(VoiceLanguage language) {
        return true;
    }

    @Override public boolean needsNetwork() {
        return true;
    }

    @Override public Session open(VoiceLanguage language, Listener listener) {
        return new Session() {
            private volatile boolean cancelled;

            @Override public void accept(short[] pcm, int count) {
            }

            @Override public void finish() {
                if (!cancelled) listener.onError(RecognitionError.NO_NETWORK);
            }

            @Override public void cancel() {
                cancelled = true;
            }
        };
    }
}
