package io.lumen.launcher.download;

import java.util.concurrent.atomic.AtomicLong;

/** Thread safe download/install progress. The UI polls this; no callbacks needed. */
public class Progress {
    public final AtomicLong totalBytes = new AtomicLong();
    public final AtomicLong doneBytes = new AtomicLong();
    public final AtomicLong totalFiles = new AtomicLong();
    public final AtomicLong doneFiles = new AtomicLong();
    public volatile String stage = "";
    public volatile boolean failed;
    public volatile boolean finished;
    public volatile String error = "";
    private volatile long startedAt = System.currentTimeMillis();
    private volatile long lastBytes;
    private volatile long lastSample;
    private volatile double speed;

    public void reset(String stage) {
        totalBytes.set(0);
        doneBytes.set(0);
        totalFiles.set(0);
        doneFiles.set(0);
        this.stage = stage;
        failed = false;
        finished = false;
        error = "";
        startedAt = System.currentTimeMillis();
        lastBytes = 0;
        lastSample = startedAt;
        speed = 0;
    }

    public void addTotal(long bytes) {
        totalBytes.addAndGet(bytes);
    }

    public void addDone(long bytes) {
        doneBytes.addAndGet(bytes);
    }

    public void fileDone() {
        doneFiles.incrementAndGet();
    }

    public double fraction() {
        long total = totalBytes.get();
        if (total <= 0) {
            return totalFiles.get() == 0 ? 0 : (double) doneFiles.get() / totalFiles.get();
        }
        return Math.min(1.0, (double) doneBytes.get() / total);
    }

    public double speedBytesPerSecond() {
        long now = System.currentTimeMillis();
        if (now - lastSample > 700) {
            long delta = doneBytes.get() - lastBytes;
            double seconds = Math.max(0.001, (now - lastSample) / 1000.0);
            double current = delta / seconds;
            speed = speed == 0 ? current : speed * 0.7 + current * 0.3;
            lastBytes = doneBytes.get();
            lastSample = now;
        }
        return speed;
    }

    public long etaSeconds() {
        double s = speedBytesPerSecond();
        if (s < 1024) {
            return -1;
        }
        double left = totalBytes.get() - doneBytes.get();
        return (long) Math.max(0, left / s);
    }

    public long elapsedSeconds() {
        return (System.currentTimeMillis() - startedAt) / 1000;
    }
}
