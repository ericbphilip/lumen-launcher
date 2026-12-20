package io.lumen.launcher.content;

import io.lumen.launcher.profiles.Profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Finds .minecraft folders from other launchers and copies mods, worlds and servers. */
public final class Importer {
    public record Found(Path gameDir, String source, String name, int mods, int worlds,
                        boolean servers, String versionId, String loader) {
        public String label() {
            return source + " - " + name;
        }

        public String summary() {
            List<String> parts = new ArrayList<>();
            parts.add(worlds + (worlds == 1 ? " world" : " worlds"));
            parts.add(mods + (mods == 1 ? " mod" : " mods"));
            if (servers) {
                parts.add("server list");
            }
            if (versionId != null && !versionId.isBlank()) {
                parts.add("Minecraft " + versionId);
            }
            return String.join(" · ", parts);
        }
    }

    private Importer() {
    }

    /** Look in the usual places for game folders of other launchers. */
    public static List<Found> detect() {
        List<Found> out = new ArrayList<>();
        Set<Path> seen = new HashSet<>();
        String appData = System.getenv("APPDATA");
        String home = System.getProperty("user.home");

        if (appData != null && !appData.isBlank()) {
            Path roaming = Path.of(appData);
            add(out, seen, roaming.resolve(".minecraft"), "Minecraft Launcher", "Default");
            Prism: {
                scanInstances(out, seen, roaming.resolve("PrismLauncher").resolve("instances"), "Prism Launcher");
                scanInstances(out, seen, roaming.resolve("MultiMC").resolve("instances"), "MultiMC");
                scanInstances(out, seen, roaming.resolve("ModrinthApp").resolve("profiles"), "Modrinth App");
            }
        }
        if (home != null && !home.isBlank()) {
            Path user = Path.of(home);
            scanInstances(out, seen, user.resolve("curseforge").resolve("minecraft").resolve("Instances"), "CurseForge");
            scanInstances(out, seen, user.resolve("Documents").resolve("curseforge").resolve("minecraft")
                    .resolve("Instances"), "CurseForge");
            add(out, seen, user.resolve(".lunarclient").resolve("offline").resolve("16.1").resolve("game"),
                    "Lunar Client", "Offline");
        }
        out.sort(Comparator.comparing(Found::label, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    private static void scanInstances(List<Found> out, Set<Path> seen, Path instances, String source) {
        if (!Files.isDirectory(instances)) {
            return;
        }
        try (var dirs = Files.list(instances)) {
            for (Path dir : dirs.filter(Files::isDirectory).sorted().toList()) {
                Path game = dir.resolve("minecraft");
                if (!looksLikeGameDir(game)) {
                    game = dir.resolve(".minecraft");
                }
                if (looksLikeGameDir(game)) {
                    add(out, seen, game, source, dir.getFileName().toString());
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static void add(List<Found> out, Set<Path> seen, Path gameDir, String source, String name) {
        if (gameDir == null || !looksLikeGameDir(gameDir)) {
            return;
        }
        Path normal = gameDir.toAbsolutePath().normalize();
        if (!seen.add(normal)) {
            return;
        }
        Found found = inspect(normal, source, name);
        if (found != null) {
            out.add(found);
        }
    }

    /** True when the folder looks like a Minecraft game folder. */
    public static boolean looksLikeGameDir(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return false;
        }
        return Files.exists(dir.resolve("options.txt"))
                || Files.exists(dir.resolve("servers.dat"))
                || Files.isDirectory(dir.resolve("saves"))
                || Files.isDirectory(dir.resolve("mods"))
                || Files.isDirectory(dir.resolve("versions"));
    }

    /** Read the contents of one game folder without copying anything. */
    public static Found inspect(Path gameDir, String source, String name) {
        if (!looksLikeGameDir(gameDir)) {
            return null;
        }
        int mods = 0;
        try (var list = Files.list(gameDir.resolve("mods"))) {
            mods = (int) list.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")).count();
        } catch (Exception ignored) {
        }
        int worlds = 0;
        try (var list = Files.list(gameDir.resolve("saves"))) {
            worlds = (int) list.filter(Files::isDirectory)
                    .filter(d -> Files.exists(d.resolve("level.dat"))).count();
        } catch (Exception ignored) {
        }
        boolean servers = Files.isRegularFile(gameDir.resolve("servers.dat"));
        String version = guessVersion(gameDir, name);
        String loader = guessLoader(version);
        return new Found(gameDir, source, name == null || name.isBlank() ? "Profile" : name,
                mods, worlds, servers, version, loader);
    }

    private static String guessVersion(Path gameDir, String name) {
        Path versions = gameDir.resolve("versions");
        if (!Files.isDirectory(versions)) {
            return "";
        }
        Path best = null;
        long bestTime = Long.MIN_VALUE;
        try (var list = Files.list(versions)) {
            for (Path dir : list.filter(Files::isDirectory).toList()) {
                String id = dir.getFileName().toString();
                if ("natives".equalsIgnoreCase(id)) {
                    continue;
                }
                boolean json = Files.exists(dir.resolve(id + ".json"));
                if (!json) {
                    continue;
                }
                if (name != null && id.equalsIgnoreCase(name)) {
                    return id;
                }
                // Prefer plain release ids like "1.20.1" over loader ids.
                long score = dir.toFile().lastModified();
                if (id.matches("\\d+\\.\\d+(\\.\\d+)?")) {
                    score += 10_000_000_000L;
                }
                if (score > bestTime) {
                    bestTime = score;
                    best = dir;
                }
            }
        } catch (Exception ignored) {
        }
        return best == null ? "" : best.getFileName().toString();
    }

    public static String guessLoader(String versionId) {
        String v = versionId == null ? "" : versionId.toLowerCase(Locale.ROOT);
        if (v.contains("fabric")) {
            return "fabric";
        }
        if (v.contains("neoforge")) {
            return "neoforge";
        }
        if (v.contains("forge")) {
            return "forge";
        }
        if (v.contains("quilt")) {
            return "quilt";
        }
        return "vanilla";
    }

    /**
     * Copy mods, worlds and the server list from the found folder into a profile.
     * Returns how many items were copied. Existing files in the profile are kept.
     */
    public static int copyInto(Found found, Profile profile) throws IOException {
        profile.ensureFolders();
        int copied = 0;
        Path mods = found.gameDir().resolve("mods");
        if (Files.isDirectory(mods)) {
            try (var list = Files.list(mods)) {
                for (Path file : list.filter(Files::isRegularFile).toList()) {
                    String lower = file.getFileName().toString().toLowerCase(Locale.ROOT);
                    if (!lower.endsWith(".jar") && !lower.endsWith(".jar.disabled")) {
                        continue;
                    }
                    Path dest = profile.modsDir().resolve(file.getFileName());
                    if (!Files.exists(dest)) {
                        Files.copy(file, dest);
                        copied++;
                    }
                }
            }
        }
        Path saves = found.gameDir().resolve("saves");
        if (Files.isDirectory(saves)) {
            try (var list = Files.list(saves)) {
                for (Path world : list.filter(Files::isDirectory).toList()) {
                    if (!Files.exists(world.resolve("level.dat"))) {
                        continue;
                    }
                    Path dest = profile.savesDir().resolve(world.getFileName());
                    if (!Files.exists(dest)) {
                        io.lumen.launcher.core.Fs.copyTree(world, dest);
                        copied++;
                    }
                }
            }
        }
        Path servers = found.gameDir().resolve("servers.dat");
        if (Files.isRegularFile(servers)) {
            Path dest = profile.gameDir().resolve("servers.dat");
            if (!Files.exists(dest)) {
                Files.copy(servers, dest, StandardCopyOption.REPLACE_EXISTING);
                copied++;
            }
        }
        return copied;
    }
}
