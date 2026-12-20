package io.lumen.launcher.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Central location of every folder the launcher uses. */
public final class Dirs {
    private static Path root;
    private static boolean portable;

    private Dirs() {
    }

    public static synchronized void init(Path dataRoot, boolean portableMode) {
        root = dataRoot.toAbsolutePath().normalize();
        portable = portableMode;
    }

    public static synchronized Path root() {
        if (root == null) {
            init(defaultRoot(), false);
        }
        return root;
    }

    public static boolean portable() {
        return portable;
    }

    public static Path defaultRoot() {
        String override = System.getProperty("lumen.data");
        if (override != null && !override.isBlank()) {
            return Paths.get(override);
        }
        String env = System.getenv("LUMEN_DATA");
        if (env != null && !env.isBlank()) {
            return Paths.get(env);
        }
        // Portable: a file named portable.txt next to the launcher.
        try {
            Path appDir = Paths.get(Dirs.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                    .getParent();
            if (appDir != null && Files.exists(appDir.resolve("portable.txt"))) {
                return appDir.resolve("data");
            }
        } catch (Exception ignored) {
        }
        String appData = System.getenv("APPDATA");
        if (appData != null && !appData.isBlank()) {
            return Paths.get(appData, "LumenLauncher");
        }
        return Paths.get(System.getProperty("user.home"), ".lumen-launcher");
    }

    public static Path of(String... parts) {
        Path p = root();
        for (String part : parts) {
            p = p.resolve(part);
        }
        return p;
    }

    public static Path versions() {
        return of("versions");
    }

    public static Path libraries() {
        return of("libraries");
    }

    public static Path assets() {
        return of("assets");
    }

    public static Path assetObjects() {
        return of("assets", "objects");
    }

    public static Path assetIndexes() {
        return of("assets", "indexes");
    }

    public static Path natives(String id) {
        return of("natives", id);
    }

    public static Path cache() {
        return of("cache");
    }

    public static Path javaRuntimes() {
        return of("java");
    }

    public static Path profilesDir() {
        return of("profiles");
    }

    public static Path pluginDir() {
        return of("plugins");
    }

    public static Path logs() {
        return of("logs");
    }

    public static Path backups() {
        return of("backups");
    }

    public static Path music() {
        return of("music");
    }

    public static Path themes() {
        return of("themes");
    }

    public static Path skins() {
        return of("skins");
    }

    public static Path screenshotsCache() {
        return of("cache", "screenshots");
    }

    public static Path settings() {
        return of("settings.json");
    }

    public static Path accounts() {
        return of("accounts.json");
    }

    public static Path profilesFile() {
        return of("profiles.json");
    }

    public static Path serversFile() {
        return of("servers.json");
    }

    public static Path playtimeFile() {
        return of("playtime.json");
    }

    public static Path newsCache() {
        return of("cache", "news.json");
    }

    public static Path versionManifest() {
        return of("cache", "version_manifest_v2.json");
    }

    public static Path ensure(Path dir) {
        try {
            return Files.createDirectories(dir);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create folder: " + dir, e);
        }
    }

    public static void ensureBase() {
        ensure(root());
        ensure(versions());
        ensure(libraries());
        ensure(assets());
        ensure(assetObjects());
        ensure(assetIndexes());
        ensure(cache());
        ensure(javaRuntimes());
        ensure(profilesDir());
        ensure(pluginDir());
        ensure(logs());
        ensure(backups());
        ensure(music());
        ensure(themes());
        ensure(skins());
    }
}
