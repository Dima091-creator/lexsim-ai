package uz.lexsim.voicecore;

import android.os.SystemClock;
import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Модель остаётся в памяти, пока ею кто-то пользуется, и выгружается после простоя. Из ядра Sofi. */
final class AsrModel<T> {
    private static final long RETRY_MS = 30_000;
    private static final ScheduledThreadPoolExecutor REAPER = new ScheduledThreadPoolExecutor(1, work -> {
        Thread thread = new Thread(work, "lexsim-asr-idle");
        thread.setDaemon(true);
        return thread;
    });
    static { REAPER.setRemoveOnCancelPolicy(true); }

    private final Executor loader;
    private final Consumer<T> release;
    private final long idleMs;
    private T model;
    private boolean loading;
    private IOException failure;
    private long retryAt;
    private int users;
    private boolean discardWhenIdle;
    private ScheduledFuture<?> idle;
    private long generation;

    AsrModel(Executor loader, Consumer<T> release, long idleMs) {
        this.loader = loader;
        this.release = release;
        this.idleMs = idleMs;
    }

    synchronized void warm(Callable<T> open) {
        if (model != null || loading || SystemClock.elapsedRealtime() < retryAt) return;
        loading = true;
        failure = null;
        try {
            loader.execute(() -> load(open));
        } catch (RuntimeException rejected) {
            failure = new IOException("Cannot schedule ASR model load", rejected);
            retryAt = SystemClock.elapsedRealtime() + RETRY_MS;
            loading = false;
            notifyAll();
        }
    }

    private void load(Callable<T> open) {
        T loaded = null;
        IOException error = null;
        try {
            loaded = open.call();
        } catch (Exception | LinkageError ex) {
            error = new IOException("Cannot load local ASR model", ex);
        } finally {
            synchronized (this) {
                model = loaded;
                failure = error;
                if (error != null) retryAt = SystemClock.elapsedRealtime() + RETRY_MS;
                loading = false;
                if (model != null) scheduleIdle(idleMs);
                notifyAll();
            }
        }
    }

    synchronized boolean ready() { return model != null && !discardWhenIdle; }

    void discardIdle() {
        T expired;
        synchronized (this) {
            if (users != 0 || loading) return;
            cancelIdle();
            expired = model;
            model = null;
            discardWhenIdle = false;
            failure = null;
            retryAt = 0;
        }
        if (expired != null) release.accept(expired);
    }

    synchronized Lease<T> acquire(long deadline) throws InterruptedException, IOException {
        while (loading) {
            long remaining = deadline - SystemClock.elapsedRealtime();
            if (remaining <= 0) return null;
            wait(remaining);
        }
        if (Thread.interrupted()) throw new InterruptedException();
        if (failure != null) throw failure;
        if (model == null || discardWhenIdle) return null;
        cancelIdle();
        users++;
        return new Lease<>(this, model);
    }

    private void relinquish(boolean discard) {
        T expired = null;
        synchronized (this) {
            discardWhenIdle |= discard;
            if (--users == 0) {
                if (discardWhenIdle) {
                    cancelIdle();
                    expired = model;
                    model = null;
                    discardWhenIdle = false;
                } else scheduleIdle(idleMs);
            }
        }
        if (expired != null) release.accept(expired);
    }

    private void scheduleIdle(long delay) {
        cancelIdle();
        long expected = generation;
        idle = REAPER.schedule(() -> evict(expected), delay, TimeUnit.MILLISECONDS);
    }

    private void cancelIdle() {
        generation++;
        if (idle != null) idle.cancel(false);
        idle = null;
    }

    private void evict(long expected) {
        T expired;
        synchronized (this) {
            if (users != 0 || expected != generation) return;
            expired = model;
            model = null;
            discardWhenIdle = false;
            idle = null;
        }
        if (expired != null) release.accept(expired);
    }

    static final class Lease<T> implements AutoCloseable {
        private AsrModel<T> owner;
        final T model;
        private boolean discard;

        private Lease(AsrModel<T> owner, T model) {
            this.owner = owner;
            this.model = model;
        }

        void discard() { discard = true; }

        @Override public void close() {
            if (owner == null) return;
            owner.relinquish(discard);
            owner = null;
        }
    }
}
