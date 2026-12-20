package io.lumen.launcher.launch;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.download.Progress;
import io.lumen.launcher.download.VersionFiles;
import io.lumen.launcher.java.JavaManager;
import io.lumen.launcher.model.Account;
import io.lumen.launcher.model.VersionJson;
import io.lumen.launcher.profiles.Profile;
import io.lumen.launcher.profiles.ProfileStore;
import io.lumen.launcher.versions.VersionService;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

/** Prepares files, starts Minecraft, captures the log and tracks playtime. */
public final class LaunchService {
    public interface LogSink {
        void line(String line);
    }

    public static class GameSession {
        public final String profileId;
        public final String versionId;
        public final Path logFile;
        public final Process process;
        public final long startedAt = System.currentTimeMillis();
        public final Deque<String> lines = new ArrayDeque<>();
        public volatile boolean menuReached;
        public volatile boolean killed;
        public volatile CrashAnalyzer.CrashReport crash;
        public volatile int exitCode = Integer.MIN_VALUE;

        GameSession(String profileId, String versionId, Path logFile, Process process) {
            this.profileId = profileId;
            this.versionId = versionId;
            this.logFile = logFile;
            this.process = process;
        }

        public boolean isRunning() {
            return process.isAlive();
        }

        public synchronized void append(String line) {
            lines.addLast(line);
            while (lines.size() > 5000) {
                lines.removeFirst();
            }
        }

        public synchronized String log() {
            return String.join("\n", lines);
        }

        public long secondsPlayed() {
            return (System.currentTimeMillis() - startedAt) / 1000;
        }
    }

    private static volatile GameSession active;

    private LaunchService() {
    }

    public static GameSession active() {
        return active;
    }

    public static VersionJson prepare(Profile profile, Progress progress) throws Exception {
        if (profile.versionId == null || profile.versionId.isBlank()) {
            throw new IOException("This profile has no Minecraft version yet.");
        }
        VersionJson v = VersionService.merged(profile.versionId);
        profile.ensureFolders();
        if (!VersionFiles.readyToLaunch(v, profile.versionId)) {
            progress.reset("Checking files");
            VersionFiles.install(v, profile.versionId, progress, io.lumen.launcher.core.Settings.get().downloadThreads,
                    () -> false);
        }
        if (!VersionFiles.readyToLaunch(v, profile.versionId)) {
            throw new IOException("Game files are incomplete. Use Verify files for this profile.");
        }
        return v;
    }

    public static GameSession launch(Profile profile, Account account, VersionJson version,
                                     JavaManager.JavaInstall java, String quickJoin,
                                     LogSink sink) throws Exception {
        if (active != null && active.isRunning()) {
            throw new IOException("Minecraft is already running.");
        }
        profile.ensureFolders();
        runHook(profile.preLaunch, profile, "pre-launch");

        List<String> command = LaunchCommand.build(version, profile, account, java, quickJoin);
        Path logFile = profile.gameDir().resolve("logs")
                .resolve("lumen-" + Instant.now().toString().replace(':', '-').substring(0, 19) + ".log");
        Files.createDirectories(logFile.getParent());
        Files.writeString(logFile, "Lumen command:\n" + LaunchCommand.preview(command) + "\n\n",
                StandardCharsets.UTF_8);

        ProcessBuilder pb = new ProcessBuilder(command);
        pb.directory(profile.gameDir().toFile());
        pb.redirectErrorStream(true);
        if (profile.env != null) {
            for (var e : profile.env.entrySet()) {
                if (e.getKey() != null && !e.getKey().isBlank()) {
                    pb.environment().put(e.getKey(), e.getValue() == null ? "" : e.getValue());
                }
            }
        }
        Process process;
        try {
            process = pb.start();
        } catch (IOException e) {
            throw new IOException("Cannot start Java: " + e.getMessage(), e);
        }
        GameSession session = new GameSession(profile.id, version.id, logFile, process);
        active = session;
        BufferedWriter writer = Files.newBufferedWriter(logFile, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        Thread reader = new Thread(() -> {
            try (BufferedReader in = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = in.readLine()) != null) {
                    session.append(line);
                    if (isMenuLine(line)) {
                        session.menuReached = true;
                    }
                    try {
                        writer.write(line);
                        writer.newLine();
                    } catch (IOException ignored) {
                    }
                    if (sink != null) {
                        try {
                            sink.line(line);
                        } catch (Exception ignored) {
                        }
                    }
                }
            } catch (IOException e) {
                Logs.get().debug("Game log ended: {}", e.toString());
            } finally {
                try {
                    writer.close();
                } catch (IOException ignored) {
                }
            }
        }, "game-log");
        reader.setDaemon(true);
        reader.start();

        Thread watcher = new Thread(() -> {
            try {
                int code = process.waitFor();
                reader.join(2000);
                session.exitCode = code;
                long seconds = session.secondsPlayed();
                if (!session.killed) {
                    PlaytimeStore.get().record(profile, seconds, version.id);
                }
                if (code != 0 && !session.killed) {
                    String crashText = CrashAnalyzer.latestCrashReport(profile.gameDir());
                    session.crash = CrashAnalyzer.analyze(session.log() + "\n" + crashText, code);
                }
                runHook(profile.postExit, profile, "post-exit");
                Logs.get().info("Minecraft exited with code {} after {}s", code, seconds);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                if (active == session) {
                    active = null;
                }
            }
        }, "game-watch");
        watcher.setDaemon(true);
        watcher.start();
        Logs.get().info("Minecraft started: {}", version.id);
        return session;
    }

    public static void onExit(GameSession session, Consumer<GameSession> callback) {
        Thread t = new Thread(() -> {
            try {
                session.process.waitFor();
                Thread.sleep(300);
                callback.accept(session);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "game-exit-callback");
        t.setDaemon(true);
        t.start();
    }

    private static boolean isMenuLine(String line) {
        String lower = line.toLowerCase();
        // "Setting user" comes before the window opens, so it does not prove the menu.
        return lower.contains("sound engine started")
                || lower.contains("backend library: lwjgl");
    }

    public static boolean kill(GameSession session) {
        if (session == null || !session.process.isAlive()) {
            return false;
        }
        session.killed = true;
        try {
            session.process.descendants().forEach(ProcessHandle::destroyForcibly);
            session.process.destroyForcibly();
            if (session.process.isAlive()) {
                String os = System.getProperty("os.name", "").toLowerCase();
                if (os.contains("win")) {
                    new ProcessBuilder("taskkill", "/PID", String.valueOf(session.process.pid()),
                            "/T", "/F").start().waitFor();
                }
            }
            return true;
        } catch (Exception e) {
            Logs.get().warn("Kill failed: {}", e.toString());
            return false;
        }
    }

    public static String buildPreview(Profile profile) throws Exception {
        VersionJson v = VersionService.merged(profile.versionId);
        Account account = io.lumen.launcher.auth.AccountStore.get().selected();
        if (account == null) {
            account = new Account();
            account.username = "Player";
            account.uuid = "0";
        }
        JavaManager.JavaInstall java = JavaManager.resolve(profile, v, new Progress());
        return LaunchCommand.preview(LaunchCommand.build(v, profile, account, java, null));
    }

    public static void runHook(String command, Profile profile, String label) {
        if (command == null || command.isBlank()) {
            return;
        }
        try {
            Logs.get().info("Running {} command: {}", label, command);
            String os = System.getProperty("os.name", "").toLowerCase();
            List<String> cmd = os.contains("win")
                    ? List.of("cmd.exe", "/c", command)
                    : List.of("sh", "-c", command);
            Process p = new ProcessBuilder(cmd).directory(profile.gameDir().toFile())
                    .redirectErrorStream(true).start();
            p.waitFor(30, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            Logs.get().warn("{} command failed: {}", label, e.toString());
        }
    }

    public static List<String> recent(String profileId, int count) {
        GameSession s = active;
        if (s == null || !s.profileId.equals(profileId)) {
            return List.of();
        }
        synchronized (s) {
            List<String> all = new ArrayList<>(s.lines);
            return all.subList(Math.max(0, all.size() - count), all.size());
        }
    }

    static void warmup() {
        // Keeps class loading of the profile store off the launch path when the UI touches it.
        ProfileStore.get();
    }
}
