package uz.lexsim.voicecore;

import java.io.IOException;
import java.util.function.BooleanSupplier;

/** Один раз открывает микрофон заново, если он отказал до первого звука. Из ядра Sofi. */
final class Capture {
    interface Input extends AutoCloseable {
        boolean readFrame(byte[] frame, BooleanSupplier cancelled) throws IOException;
        void close();
    }
    static final class Failure extends IOException {
        Failure(String message) { super(message); }
    }
    interface Open { Input open() throws IOException; }
    interface Reader<T> { T read(Input mic, Runnable first) throws IOException; }

    static <T> T run(Open open, Reader<T> reader, BooleanSupplier cancelled, Runnable ready)
            throws IOException {
        boolean[] started = {false};
        Runnable first = () -> {
            if (!started[0] && !cancelled.getAsBoolean()) {
                started[0] = true;
                ready.run();
            }
        };
        for (int attempt = 0; !cancelled.getAsBoolean(); attempt++) {
            try (Input mic = open.open()) {
                if (cancelled.getAsBoolean()) return null;
                return reader.read(mic, first);
            } catch (Failure fault) {
                if (started[0] || attempt != 0 || cancelled.getAsBoolean()) throw fault;
                android.util.Log.w("LexVoice", "capture_retry=1 cause=" + fault.getMessage());
            }
        }
        return null;
    }
}
