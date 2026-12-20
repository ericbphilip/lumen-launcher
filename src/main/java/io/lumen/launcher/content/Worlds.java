package io.lumen.launcher.content;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Fs;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.nbt.Nbt;
import io.lumen.launcher.profiles.Profile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Worlds inside a profile: list, backup, restore, copy, export. */
public final class Worlds {
    public record World(Path dir, String name, String folder, long size, long lastPlayed,
                        String gameMode, String version, boolean hardcore) {
        public String playtimeLabel() {
            if (lastPlayed <= 0) {
                return "never";
            }
            long days = (System.currentTimeMillis() - lastPlayed) / 86400000L;
            if (days == 0) {
                return "today";
            }
            if (days == 1) {
                return "yesterday";
            }
            return days + " days ago";
        }
    }

    private Worlds() {
    }

    public static List<World> list(Profile profile) {
        if (profile == null || !Files.isDirectory(profile.savesDir())) {
            return List.of();
        }
        List<World> worlds = new ArrayList<>();
        try (var dirs = Files.list(profile.savesDir())) {
            for (Path dir : dirs.filter(Files::isDirectory).toList()) {
                Path level = dir.resolve("level.dat");
                if (!Files.exists(level)) {
                    continue;
                }
                Map<String, Object> data = null;
                try (InputStream in = Files.newInputStream(level)) {
                    data = Nbt.readLevel(in);
                    Object levelData = data.get("Data");
                    if (levelData instanceof Map<?, ?> m) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> cast = (Map<String, Object>) m;
                        data = cast;
                    }
                } catch (Exception e) {
                    Logs.get().debug("Cannot read level.dat in {}: {}", dir, e.toString());
                }
                String name = data == null ? dir.getFileName().toString() : Nbt.string(data, "LevelName", dir.getFileName().toString());
                long last = data == null ? 0 : Nbt.number(data, "LastPlayed", Files.getLastModifiedTime(level).toMillis());
                int mode = data == null ? -1 : (int) Nbt.number(data, "GameType", -1);
                boolean hardcore = data != null && Nbt.number(data, "hardcore", 0) != 0;
                String version = "";
                if (data != null && data.get("Version") instanceof Map<?, ?> ver) {
                    Object n = ver.get("Name");
                    if (n instanceof String s) {
                        version = s;
                    }
                }
                worlds.add(new World(dir, name, dir.getFileName().toString(), Fs.sizeOf(dir), last,
                        gameMode(mode), version, hardcore));
            }
        } catch (IOException e) {
            Logs.get().warn("Cannot list worlds: {}", e.toString());
        }
        worlds.sort(Comparator.comparingLong(World::lastPlayed).reversed());
        return worlds;
    }

    public static String gameMode(int id) {
        return switch (id) {
            case 0 -> "Survival";
            case 1 -> "Creative";
            case 2 -> "Adventure";
            case 3 -> "Spectator";
            default -> "Unknown";
        };
    }

    public static Path backup(Profile profile, World world) throws IOException {
        Path dir = Dirs.backups().resolve("worlds").resolve(Fs.slug(profile.name));
        Files.createDirectories(dir);
        String stamp = Instant.now().toString().replace(':', '-').substring(0, 19);
        Path zip = dir.resolve(Fs.slug(world.name()) + "-" + stamp + ".zip");
        Fs.zipDir(world.dir(), zip);
        return zip;
    }

    public static void restore(Profile profile, Path zip, String folderName) throws IOException {
        Path target = profile.savesDir().resolve(Fs.safeName(folderName));
        int n = 2;
        Path base = target;
        while (Files.exists(target)) {
            target = base.resolveSibling(base.getFileName() + "-" + n++);
        }
        Fs.unzip(zip, target, null);
    }

    public static void duplicate(Profile profile, World world) throws IOException {
        Path target = profile.savesDir().resolve(world.folder() + "-copy");
        int n = 2;
        while (Files.exists(target)) {
            target = profile.savesDir().resolve(world.folder() + "-copy-" + n++);
        }
        Fs.copyTree(world.dir(), target);
    }

    public static Path export(Profile profile, World world) throws IOException {
        Path out = Dirs.backups().resolve("exports").resolve(Fs.slug(world.name()) + ".zip");
        Fs.zipDir(world.dir(), out);
        return out;
    }

    public static void delete(World world) throws IOException {
        Fs.deleteTree(world.dir());
    }

    public static List<Path> backups(Profile profile) {
        Path dir = Dirs.backups().resolve("worlds").resolve(Fs.slug(profile.name));
        List<Path> out = new ArrayList<>(Fs.list(dir, ".zip"));
        out.sort(Comparator.comparingLong((Path p) -> p.toFile().lastModified()).reversed());
        return out;
    }
}
