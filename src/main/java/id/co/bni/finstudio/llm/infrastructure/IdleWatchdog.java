package id.co.bni.finstudio.llm.infrastructure;

import java.io.Closeable;
import java.io.IOException;
import java.time.Duration;

/**
 * Read timeout per baris untuk stream SSE: JDK HttpClient hanya membatasi waktu sampai header diterima,
 * sedangkan httpx Python membatasi jeda antar-chunk. Jika tidak ada aktivitas selama {@code timeout},
 * stream ditutup sehingga pembacaan gagal, dan {@link #timedOut()} bernilai true.
 */
final class IdleWatchdog implements AutoCloseable {

    private final Closeable target;
    private final long timeoutNanos;
    private volatile long lastActivity = System.nanoTime();
    private volatile boolean timedOut;
    private volatile boolean closed;
    private final Thread thread;

    IdleWatchdog(Closeable target, Duration timeout) {
        this.target = target;
        this.timeoutNanos = timeout.toNanos();
        this.thread = Thread.ofVirtual().name("sse-idle-watchdog").start(this::watch);
    }

    void touch() {
        lastActivity = System.nanoTime();
    }

    boolean timedOut() {
        return timedOut;
    }

    private void watch() {
        while (!closed) {
            long remaining = timeoutNanos - (System.nanoTime() - lastActivity);
            if (remaining <= 0) {
                timedOut = true;
                try {
                    target.close();
                } catch (IOException ignored) {
                    // stream sudah tertutup
                }
                return;
            }
            try {
                Thread.sleep(Duration.ofNanos(Math.min(remaining, 1_000_000_000L)));
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    @Override
    public void close() {
        closed = true;
        thread.interrupt();
    }
}
