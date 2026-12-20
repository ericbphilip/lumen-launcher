/*
 * Lumen Launcher - Copyright (c) 2026 Eric B. Philip. All rights reserved.
 * Unauthorized copying, modification, or distribution of this file is not allowed.
 */
package io.lumen.launcher;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.core.Net;
import io.lumen.launcher.core.Settings;
import io.lumen.launcher.ui.LauncherApp;
import io.lumen.launcher.launch.LaunchCli;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** Entry point. Starts the JavaFX launcher, or a headless smoke check with --smoke. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        boolean smoke = false;
        boolean portable = false;
        boolean cliInstallOnly = false;
        Path data = null;
        String launchProfile = null;
        String cliVersion = null;
        String cliUser = "Steve";
        int cliSeconds = 180;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--smoke" -> smoke = true;
                case "--portable" -> portable = true;
                case "--cli-version" -> {
                    if (i + 1 < args.length) {
                        cliVersion = args[++i];
                    }
                }
                case "--cli-install-only" -> cliInstallOnly = true;
                case "--cli-user" -> {
                    if (i + 1 < args.length) {
                        cliUser = args[++i];
                    }
                }
                case "--cli-seconds" -> {
                    if (i + 1 < args.length) {
                        cliSeconds = Integer.parseInt(args[++i]);
                    }
                }
                case "--data" -> {
                    if (i + 1 < args.length) {
                        data = Path.of(args[++i]);
                    }
                }
                case "--launch" -> {
                    if (i + 1 < args.length) {
                        launchProfile = args[++i];
                    }
                }
                default -> Logs.get().debug("Unknown argument: {}", args[i]);
            }
        }

        if (data == null) {
            data = Dirs.defaultRoot();
        }
        Dirs.init(data, portable);
        System.setProperty("lumen.logs", Dirs.ensure(Dirs.logs()).toString());
        Dirs.ensureBase();
        System.setProperty("java.awt.headless", "false");

        Logs.get().info("Lumen Launcher starting. Data folder: {}", Dirs.root());
        Logs.get().info("Java {} ({})", System.getProperty("java.version"), System.getProperty("java.vendor"));

        if (smoke) {
            int code = io.lumen.launcher.Smoke.run();
            Logs.get().info("Smoke check finished with code {}", code);
            System.exit(code);
            return;
        }

        if (cliVersion != null) {
            int code = io.lumen.launcher.launch.LaunchCli.run(cliVersion, cliUser, cliSeconds, cliInstallOnly);
            System.exit(code);
            return;
        }

        try {
            Settings settings = Settings.get();
            settings.normalise();
            LauncherApp.startWith(launchProfile, args);
        } catch (Throwable t) {
            Logs.get().error("Launcher failed to start", t);
            System.err.println("Launcher failed: " + t);
            System.exit(1);
        }
    }

    public static String version() {
        return "1.0.0";
    }

    public static String userAgent() {
        return Net.USER_AGENT;
    }

    public static boolean isPortable() {
        return Files.exists(Dirs.root().resolve("portable.txt")) || Dirs.portable();
    }

    public static String argLine() {
        return String.join(" ", Arrays.asList(System.getProperty("sun.java.command", "")));
    }
}
