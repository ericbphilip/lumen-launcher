package io.lumen.launcher.launch;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.download.Assets;
import io.lumen.launcher.download.VersionFiles;
import io.lumen.launcher.java.JavaManager;
import io.lumen.launcher.model.Account;
import io.lumen.launcher.model.VersionJson;
import io.lumen.launcher.profiles.Profile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pure command builder, so the launch line can be unit tested without starting the game. */
public final class LaunchCommand {
    private LaunchCommand() {
    }

    public static List<String> build(VersionJson v, Profile profile, Account account,
                                     JavaManager.JavaInstall java, String quickJoin) {
        List<String> cmd = new ArrayList<>();
        cmd.add(java.exe().toString());
        int ram = Math.max(1024, profile.ramMb);
        cmd.add("-Xmx" + ram + "M");
        cmd.add("-Xms" + Math.min(ram / 2, 2048) + "M");
        cmd.addAll(splitArgs(profile.jvmArgs));

        Path natives = Dirs.natives(v.id);
        Path gameDir = profile.gameDir();
        String indexId = Assets.indexOf(v);
        String gameAssets = indexId == null ? Dirs.assets().toString()
                : Dirs.assets().resolve("virtual").resolve(indexId).toString();

        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("auth_player_name", account.username == null ? "Player" : account.username);
        vars.put("version_name", v.id);
        vars.put("game_directory", gameDir.toString());
        vars.put("assets_root", Dirs.assets().toString());
        vars.put("game_assets", gameAssets);
        vars.put("assets_index_name", indexId == null ? "legacy" : indexId);
        vars.put("auth_uuid", account.uuidUndashed());
        vars.put("auth_access_token", account.accessToken == null || account.accessToken.isBlank()
                ? "0" : account.accessToken);
        vars.put("auth_session", account.accessToken == null ? "0" : account.accessToken);
        vars.put("clientid", io.lumen.launcher.core.Settings.get().microsoftClientId);
        vars.put("auth_xuid", account.xuid == null ? "" : account.xuid);
        vars.put("user_type", account.isOffline() ? "legacy" : "msa");
        vars.put("version_type", v.type == null ? "release" : v.type);
        vars.put("natives_directory", natives.toString());
        vars.put("launcher_name", "LumenLauncher");
        vars.put("launcher_version", "1.0.0");
        vars.put("classpath", Arguments.classpath(VersionFiles.classpath(v, v.id).stream()
                .map(Path::toString).toList()));
        vars.put("classpath_separator", System.getProperty("path.separator"));
        vars.put("library_directory", Dirs.libraries().toString());
        vars.put("resolution_width", String.valueOf(profile.width));
        vars.put("resolution_height", String.valueOf(profile.height));
        vars.put("user_properties", "{}");
        vars.put("version_name_folder", v.id);

        Map<String, Boolean> features = new HashMap<>();
        features.put("is_demo_user", false);
        features.put("has_custom_resolution", true);
        // Quick play is added by us below, so the official quick-play parameters stay off.
        features.put("has_quick_plays_support", false);
        features.put("is_quick_play_singleplayer", false);
        features.put("is_quick_play_multiplayer", false);
        features.put("is_quick_play_realms", false);

        List<String> jvm;
        boolean modern = v.arguments != null && v.arguments.jvm != null && !v.arguments.jvm.isEmpty();
        if (modern) {
            jvm = Arguments.collect(v.arguments.jvm, vars, features);
        } else {
            jvm = new ArrayList<>(List.of("-Djava.library.path=" + natives,
                    "-cp", vars.get("classpath")));
        }
        if (jvm.stream().noneMatch(a -> a.startsWith("-Djava.library.path"))) {
            jvm.add("-Djava.library.path=" + natives);
        }
        jvm.add("-Dminecraft.launcher.brand=LumenLauncher");
        jvm.add("-Dminecraft.launcher.version=1.0.0");
        jvm.add("-Dlog4j2.formatMsgNoLookups=true");
        jvm.add("-Dfml.ignoreInvalidMinecraftCertificates=true");
        jvm.add("-Dfml.ignorePatchDiscrepancies=true");
        jvm.add("-Dfile.encoding=UTF-8");
        if (v.logging != null && v.logging.client != null && v.logging.client.argument != null) {
            Path config = Dirs.assets().resolve("log_configs")
                    .resolve(v.logging.client.file != null && v.logging.client.file.id != null
                            ? v.logging.client.file.id : "client.xml");
            if (Files.exists(config)) {
                jvm.add(v.logging.client.argument.replace("${path}", config.toString()));
            }
        }
        addPerfFlags(jvm, profile.jvmArgs);
        cmd.addAll(jvm);

        if (v.mainClass == null) {
            throw new IllegalStateException("Version JSON has no main class");
        }
        cmd.add(v.mainClass);

        if (v.arguments != null && v.arguments.game != null && !v.arguments.game.isEmpty()) {
            cmd.addAll(Arguments.collect(v.arguments.game, vars, features));
        } else if (v.minecraftArguments != null) {
            cmd.addAll(Arguments.splitLegacy(v.minecraftArguments, vars));
        }
        if (quickJoin != null && !quickJoin.isBlank()) {
            boolean modernQuickPlay = supportsQuickPlay(v);
            if (modernQuickPlay) {
                cmd.add("--quickPlayMultiplayer");
                cmd.add(quickJoin);
            } else {
                String[] parts = quickJoin.split(":", 2);
                cmd.add("--server");
                cmd.add(parts[0]);
                cmd.add("--port");
                cmd.add(parts.length > 1 ? parts[1] : "25565");
            }
        }
        return cmd;
    }

    /** Safe G1GC tuning for smooth frame times. Flags the player already set are skipped. */
    private static final List<String> PERF_FLAGS = List.of(
            "-XX:+UseG1GC",
            "-XX:+ParallelRefProcEnabled",
            "-XX:MaxGCPauseMillis=200",
            "-XX:G1NewSizePercent=30",
            "-XX:G1MaxNewSizePercent=40",
            "-XX:G1HeapRegionSize=8M",
            "-XX:G1ReservePercent=20",
            "-XX:G1HeapWastePercent=5",
            "-XX:G1MixedGCCountTarget=4",
            "-XX:InitiatingHeapOccupancyPercent=15",
            "-XX:G1MixedGCLiveThresholdPercent=90",
            "-XX:G1RSetUpdatingPauseTimePercent=5",
            "-XX:SurvivorRatio=32",
            "-XX:MaxTenuringThreshold=1",
            "-XX:+DisableExplicitGC",
            "-XX:+PerfDisableSharedMem");

    private static void addPerfFlags(List<String> jvm, String userArgs) {
        java.util.Set<String> have = new java.util.HashSet<>();
        for (String a : splitArgs(userArgs)) {
            have.add(optionKey(a));
        }
        for (String a : jvm) {
            have.add(optionKey(a));
        }
        List<String> add = new ArrayList<>();
        for (String flag : PERF_FLAGS) {
            if (!have.contains(optionKey(flag))) {
                add.add(flag);
            }
        }
        if (add.contains("-XX:G1MixedGCLiveThresholdPercent=90")
                && !have.contains("-XX:+UnlockExperimentalVMOptions")) {
            add.add(0, "-XX:+UnlockExperimentalVMOptions");
        }
        jvm.addAll(add);
    }

    private static String optionKey(String arg) {
        if (arg == null || !arg.startsWith("-XX:")) {
            return String.valueOf(arg);
        }
        String s = arg.substring(4);
        if (s.startsWith("+") || s.startsWith("-")) {
            return s;
        }
        int eq = s.indexOf('=');
        return eq < 0 ? s : s.substring(0, eq);
    }

    public static boolean supportsQuickPlay(VersionJson v) {
        if (v.releaseTime != null) {
            try {
                java.time.OffsetDateTime t = java.time.OffsetDateTime.parse(v.releaseTime);
                return t.isAfter(java.time.OffsetDateTime.parse("2023-05-01T00:00:00Z"));
            } catch (Exception ignored) {
            }
        }
        String id = v.id == null ? "" : v.id;
        return id.startsWith("1.20") || id.startsWith("1.21") || id.startsWith("2")
                || id.compareTo("1.20") > 0;
    }

    /** Split a JVM argument string, keeping "quoted values" together. */
    public static List<String> splitArgs(String text) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return out;
        }
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (char c : text.toCharArray()) {
            if (c == '"') {
                quoted = !quoted;
            } else if (Character.isWhitespace(c) && !quoted) {
                if (current.length() > 0) {
                    out.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0) {
            out.add(current.toString());
        }
        return out;
    }

    public static String preview(List<String> cmd) {
        StringBuilder sb = new StringBuilder();
        for (String part : cmd) {
            if (part.contains(" ")) {
                sb.append('"').append(part).append('"');
            } else {
                sb.append(part);
            }
            sb.append('\n');
        }
        return sb.toString();
    }
}
