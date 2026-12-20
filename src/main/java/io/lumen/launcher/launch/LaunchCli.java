package io.lumen.launcher.launch;

import io.lumen.launcher.auth.AccountStore;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.download.Progress;
import io.lumen.launcher.download.VersionFiles;
import io.lumen.launcher.java.JavaManager;
import io.lumen.launcher.model.Account;
import io.lumen.launcher.model.VersionJson;
import io.lumen.launcher.profiles.Profile;
import io.lumen.launcher.profiles.ProfileStore;
import io.lumen.launcher.versions.VersionService;

import java.util.List;

/** Headless install/launch used for tests and the admin dev console. */
public final class LaunchCli {
    private LaunchCli() {
    }

    public static int run(String versionId, String username, int testSeconds, boolean installOnly) {
        try {
            if (versionId == null || versionId.isBlank()) {
                versionId = VersionService.latestRelease();
            }
            Logs.get().info("CLI: version {}", versionId);
            VersionJson version = VersionService.merged(versionId);

            AccountStore accounts = AccountStore.get();
            Account account = null;
            for (Account a : accounts.accounts) {
                if (a.isOffline() && (username == null || a.username.equalsIgnoreCase(username))) {
                    account = a;
                    break;
                }
            }
            if (account == null) {
                account = accounts.addOffline(username == null || username.isBlank() ? "Steve" : username,
                        "", "classic");
            }

            ProfileStore profiles = ProfileStore.get();
            Profile profile = null;
            for (Profile p : profiles.profiles) {
                if (versionId.equals(p.versionId) && p.name.startsWith("CLI")) {
                    profile = p;
                    break;
                }
            }
            if (profile == null) {
                profile = profiles.create("CLI " + versionId, "vanilla", versionId, "vanilla");
            }
            profile.ramMb = Math.max(profile.ramMb, 2048);

            Progress progress = new Progress();
            final VersionJson v = version;
            final Profile prof = profile;
            final String installId = versionId;
            Thread installer = new Thread(() -> {
                try {
                    progress.reset("Checking files");
                    VersionFiles.install(v, installId, progress,
                            io.lumen.launcher.core.Settings.get().downloadThreads, () -> false);
                } catch (Exception e) {
                    progress.failed = true;
                    progress.error = e.toString();
                    progress.finished = true;
                }
            }, "cli-install");
            installer.setDaemon(true);
            installer.start();
            long start = System.currentTimeMillis();
            while (installer.isAlive()) {
                Thread.sleep(2000);
                System.out.printf("  %-22s %5.1f%%  %s / %s  %.1f MB/s  ETA %s%n",
                        progress.stage, progress.fraction() * 100,
                        io.lumen.launcher.core.Fs.humanBytes(progress.doneBytes.get()),
                        io.lumen.launcher.core.Fs.humanBytes(progress.totalBytes.get()),
                        progress.speedBytesPerSecond() / 1048576.0,
                        progress.etaSeconds() < 0 ? "?" : progress.etaSeconds() + "s");
                if (System.currentTimeMillis() - start > 20 * 60 * 1000) {
                    System.out.println("Install is taking very long. Stop.");
                    return 2;
                }
            }
            if (progress.failed) {
                System.out.println("INSTALL FAILED: " + progress.error);
                return 3;
            }
            System.out.printf("Files ready in %.1fs (%d files).%n",
                    (System.currentTimeMillis() - start) / 1000.0, progress.doneFiles.get());
            if (installOnly) {
                System.out.println("INSTALL OK");
                return 0;
            }

            JavaManager.JavaInstall java = JavaManager.resolve(profile, version, new Progress());
            System.out.println("Java: " + java.label());
            LaunchService.GameSession session = LaunchService.launch(profile, account, version, java, null,
                    line -> {
                        if (line.toLowerCase().contains("error") || line.toLowerCase().contains("exception")) {
                            System.out.println("  [game] " + line);
                        }
                    });
            long timeout = System.currentTimeMillis() + Math.max(30, testSeconds) * 1000L;
            boolean sawMenu = false;
            while (System.currentTimeMillis() < timeout) {
                Thread.sleep(1000);
                if (session.menuReached) {
                    sawMenu = true;
                    break;
                }
                if (!session.process.isAlive()) {
                    break;
                }
            }
            if (sawMenu) {
                System.out.println("LAUNCH OK: game reached the main menu.");
                Thread.sleep(4000);
            } else if (session.process.isAlive()) {
                System.out.println("LAUNCH PARTIAL: process is alive but the main menu was not seen.");
            } else {
                System.out.println("LAUNCH FAILED: game exited with " + session.process.exitValue());
            }
            LaunchService.kill(session);
            Thread.sleep(1500);
            if (session.crash != null) {
                System.out.println(session.crash.asText());
            } else if (!sawMenu) {
                System.out.println(CrashAnalyzer.tail(session.log(), 40));
            }
            return sawMenu ? 0 : 4;
        } catch (Exception e) {
            Logs.get().error("CLI launch failed", e);
            System.out.println("ERROR: " + e);
            return 5;
        }
    }

    public static List<String> preview(String versionId) throws Exception {
        io.lumen.launcher.profiles.Profile p = io.lumen.launcher.profiles.ProfileStore.get().selected();
        if (p == null) {
            return List.of();
        }
        return List.of(LaunchService.buildPreview(p));
    }
}
