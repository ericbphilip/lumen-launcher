package io.lumen.launcher.download;

import io.lumen.launcher.core.Fs;
import io.lumen.launcher.core.Logs;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** Parallel file downloader with retries, resume, SHA-1 checks and mirror fallback. */
public final class Downloader {
    public record Job(String name, String url, Path dest, String sha1, long size) {
    }

    public static class Result {
        public final List<String> errors = new CopyOnWriteArrayList<>();
        public volatile boolean cancelled;

        public boolean ok() {
            return errors.isEmpty() && !cancelled;
        }
    }

    private Downloader() {
    }

    /** Download every job, delete nothing else, and verify each file. */
    public static Result downloadAll(List<Job> jobs, Progress progress, BooleanSupplier cancelled, int threads) {
        Result result = new Result();
        if (progress == null) {
            progress = new Progress();
        }
        final Progress prog = progress;
        int workers = Math.max(1, Math.min(32, threads));
        Semaphore gate = new Semaphore(workers);
        List<Thread> running = new CopyOnWriteArrayList<>();
        List<Job> pending = new ArrayList<>();

        for (Job job : jobs) {
            if (cancelled != null && cancelled.getAsBoolean()) {
                result.cancelled = true;
                break;
            }
            progress.addTotal(Math.max(0, job.size()));
            progress.totalFiles.incrementAndGet();
            if (job.size() > 0 && Fs.verify(job.dest(), job.sha1(), job.size())) {
                progress.addDone(job.size());
                progress.fileDone();
            } else {
                pending.add(job);
            }
        }
        if (pending.isEmpty()) {
            progress.finished = true;
            return result;
        }

        for (Job job : pending) {
            gate.acquireUninterruptibly();
            Thread t = Thread.ofVirtual().start(() -> {
                try {
                    if (cancelled != null && cancelled.getAsBoolean()) {
                        result.cancelled = true;
                        return;
                    }
                    downloadWithRetry(job, prog, cancelled);
                    prog.fileDone();
                } catch (Exception e) {
                    Logs.get().warn("Download failed: {} ({})", job.name(), e.toString());
                    result.errors.add(job.name() + ": " + e.getMessage());
                } finally {
                    gate.release();
                }
            });
            running.add(t);
        }
        for (Thread t : running) {
            try {
                t.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        progress.failed = !result.errors.isEmpty();
        progress.finished = true;
        if (!result.errors.isEmpty()) {
            progress.error = result.errors.get(0);
            io.lumen.launcher.core.Net.setOnline(false);
        }
        return result;
    }

    private static void downloadWithRetry(Job job, Progress progress, BooleanSupplier cancelled) throws Exception {
        Path part = job.dest().resolveSibling(job.dest().getFileName() + ".part");
        Files.createDirectories(job.dest().getParent());
        if (Files.exists(job.dest()) && !Fs.verify(job.dest(), job.sha1(), job.size())) {
            Files.deleteIfExists(job.dest());
        }
        if (Files.exists(job.dest()) && Fs.verify(job.dest(), job.sha1(), job.size())) {
            progress.addDone(job.size());
            return;
        }
        Exception last = null;
        List<String> urls = mirroredUrls(job.url());
        for (int attempt = 1; attempt <= 3; attempt++) {
            for (String url : urls) {
                if (cancelled != null && cancelled.getAsBoolean()) {
                    return;
                }
                try {
                    fetch(url, part, job, progress);
                    if (Fs.verify(part, job.sha1(), job.size())) {
                        Files.move(part, job.dest(), StandardCopyOption.REPLACE_EXISTING);
                        progress.addDone(job.size());
                        io.lumen.launcher.core.Net.setOnline(true);
                        return;
                    }
                    last = new IOException("checksum mismatch for " + job.name());
                    Files.deleteIfExists(part);
                } catch (Exception e) {
                    last = e;
                    if (attempt == 3) {
                        Logs.get().debug("Attempt {} failed for {}: {}", attempt, url, e.toString());
                    }
                }
            }
            sleep(300L * attempt);
        }
        throw last == null ? new IOException("download failed") : last;
    }

    private static void fetch(String url, Path part, Job job, Progress progress) throws Exception {
        long existing = Files.exists(part) ? Files.size(part) : 0;
        if (job.size() > 0 && existing > job.size()) {
            Files.deleteIfExists(part);
            existing = 0;
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(10))
                .header("User-Agent", io.lumen.launcher.core.Net.USER_AGENT)
                .GET();
        if (existing > 0) {
            b.header("Range", "bytes=" + existing + "-");
        }
        HttpResponse<InputStream> res = io.lumen.launcher.core.Net.client()
                .send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
        int code = res.statusCode();
        if (code >= 400) {
            throw new IOException("HTTP " + code);
        }
        long writeAt = existing;
        if (code == 200 && existing > 0) {
            writeAt = 0;
        }
        long count = 0;
        java.nio.file.OpenOption[] opts = writeAt == 0
                ? new java.nio.file.OpenOption[]{java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.TRUNCATE_EXISTING, java.nio.file.StandardOpenOption.WRITE}
                : new java.nio.file.OpenOption[]{java.nio.file.StandardOpenOption.APPEND};
        try (InputStream in = res.body();
             OutputStream out = Files.newOutputStream(part, opts)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                count += n;
                progress.addDone(n);
                if (progress.doneBytes.get() > progress.totalBytes.get() && progress.totalBytes.get() > 0) {
                    progress.totalBytes.set(progress.doneBytes.get());
                }
            }
        }
        if (writeAt == 0 && Files.size(part) == 0) {
            throw new IOException("empty file");
        }
        if (job.size() > 0 && Files.size(part) != job.size()) {
            throw new IOException("size mismatch: got " + Files.size(part) + " expected " + job.size());
        }
        Logs.get().debug("Downloaded {} ({} bytes)", job.name(), count);
    }

    /** Alternate mirrors for Mojang hosts, used when the main host fails. */
    public static List<String> mirroredUrls(String url) {
        List<String> urls = new ArrayList<>();
        urls.add(url);
        if (url == null) {
            return urls;
        }
        String alt = url
                .replace("https://piston-meta.mojang.com", "https://bmclapi2.bangbang93.com")
                .replace("https://launchermeta.mojang.com", "https://bmclapi2.bangbang93.com")
                .replace("https://piston-data.mojang.com", "https://bmclapi2.bangbang93.com")
                .replace("https://launcher.mojang.com", "https://bmclapi2.bangbang93.com")
                .replace("https://libraries.minecraft.net", "https://bmclapi2.bangbang93.com/maven")
                .replace("https://resources.download.minecraft.net", "https://bmclapi2.bangbang93.com/assets");
        if (!alt.equals(url)) {
            urls.add(alt);
        }
        return urls;
    }

    public static boolean waitFor(Result result, long seconds) {
        long end = System.currentTimeMillis() + seconds * 1000;
        while (System.currentTimeMillis() < end) {
            if (result.ok() || !result.errors.isEmpty()) {
                return result.ok();
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                return false;
            }
        }
        return result.ok();
    }

    private static void sleep(long ms) {
        try {
            TimeUnit.MILLISECONDS.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
