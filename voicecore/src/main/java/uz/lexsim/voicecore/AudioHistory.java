package uz.lexsim.voicecore;

/** Последние 16 секунд звука на тех же часах, что и распознавание. Из ядра Sofi. */
final class AudioHistory {
    private static final int RATE = Microphone.RATE;
    private static final int FRAME_BYTES = Microphone.FRAME_BYTES;
    private static final int FRAME_MS = Microphone.FRAME_MS;
    private static final int HISTORY_FRAMES = 16000 / FRAME_MS;
    private final byte[] history = new byte[HISTORY_FRAMES * FRAME_BYTES];
    private long frameCount;

    // Require an acoustic break before interpreting any buffered continuation.
    // Return -1 for a connected sentence, 0 for stop alone, otherwise the
    // start of a real quiet gap. No decoded word is forwarded to the next ASR.
    double stopBoundary(double start,double end) {
        long a=frameAt(start), b=frameAt(end);
        long oldest=Math.max(0,frameCount-HISTORY_FRAMES);
        if (a<oldest || a>=b || b>frameCount || frameCount-b>150) return -1;
        double level=energy(a,b);
        if (a-oldest>=9 && energy(a-9,a-2)>Math.max(65*65,level*.18)) return -1;
        double quiet=Math.max(50*50,level*.008);
        long split=-1;
        for (long i=b;i+3<=Math.min(frameCount,b+10);i++) {
            if (energy(i,i+3)<quiet) { split=i; break; }
        }
        int frames=0;
        for (long i=(split<0 ? b : split+3);i<frameCount;i++)
            if (energy(i,i+1)>quiet) frames++;
        if (split<0) return frames>=10 ? -1 : 0;
        return frames<5 ? 0 : split*FRAME_MS/1000.0;
    }

    private double energy(long first, long limit) {
        long total = 0;
        for (long n=first;n<limit;n++) {
            int pos=index(n);
            for (int j=pos;j<pos+FRAME_BYTES;j+=2) {
                int sample=(short)((history[j]&255) | history[j+1]<<8);
                total+=(long)sample*sample;
            }
        }
        return total / (double)((limit-first)*(FRAME_BYTES/2));
    }

    void add(byte[] frame) {
        System.arraycopy(frame, 0, history, index(frameCount++), FRAME_BYTES);
    }

    byte[] clip(double from, double to) {
        long first = frameAt(from);
        long limit = Math.min(frameAt(to), frameCount);
        if (first < Math.max(0, frameCount - HISTORY_FRAMES) || first >= limit) return null;
        return range(first,limit,300/FRAME_MS);
    }

    private byte[] range(long first,long limit,int tail) {
        byte[] clip = new byte[((int) (limit - first) + tail) * FRAME_BYTES];
        for (long n = first; n < limit; n++) {
            System.arraycopy(history, index(n), clip, (int) (n - first) * FRAME_BYTES, FRAME_BYTES);
        }
        return clip;
    }

    static double frameTime(double seconds) {
        return frameAt(seconds) * FRAME_MS / 1000.0;
    }

    private static long frameAt(double seconds) {
        return Math.round(seconds * 1000 / FRAME_MS);
    }

    private static int index(long frame) {
        return (int) (frame % HISTORY_FRAMES) * FRAME_BYTES;
    }
}
