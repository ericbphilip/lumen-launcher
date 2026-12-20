package io.lumen.launcher.versions;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Fs;
import io.lumen.launcher.core.Json;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.core.Net;
import io.lumen.launcher.model.VersionJson;
import io.lumen.launcher.model.VersionManifest;
import io.lumen.launcher.model.VersionSummary;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Mojang version manifest, version JSON cache and inheritance merging. */
public final class VersionService {
    public static final String MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    public static final String LIBS_BASE = "https://libraries.minecraft.net/";
    public static final String ASSETS_BASE = "https://resources.download.minecraft.net/";

    private static VersionManifest manifest;
    private static long manifestLoadedAt;
    private static final Map<String, VersionJson> detailCache = new HashMap<>();
    private static final Map<String, VersionJson> mergedCache = new HashMap<>();

    private VersionService() {
    }

    public static synchronized VersionManifest manifest() throws IOException, InterruptedException {
        if (manifest != null) {
            return manifest;
        }
        Path file = Dirs.versionManifest();
        if (Files.exists(file)) {
            try {
                VersionManifest cached = Json.read(file, VersionManifest.class);
                if (cached != null && cached.versions != null && !cached.versions.isEmpty()) {
                    manifest = cached;
                    manifestLoadedAt = Files.getLastModifiedTime(file).toMillis();
                    return manifest;
                }
            } catch (Exception e) {
                Logs.get().warn("Bad manifest cache: {}", e.toString());
            }
        }
        return refresh();
    }

    public static synchronized VersionManifest refresh() throws IOException, InterruptedException {
        VersionManifest fresh = Json.GSON.fromJson(Net.getString(MANIFEST_URL), VersionManifest.class);
        if (fresh == null || fresh.versions == null || fresh.versions.isEmpty()) {
            throw new IOException("Version manifest was empty");
        }
        manifest = fresh;
        manifestLoadedAt = System.currentTimeMillis();
        Json.write(Dirs.versionManifest(), fresh);
        return fresh;
    }

    /** Cached manifest only. Never touches the network. */
    public static synchronized VersionManifest cachedManifest() {
        if (manifest != null) {
            return manifest;
        }
        try {
            Path file = Dirs.versionManifest();
            if (Files.exists(file)) {
                manifest = Json.read(file, VersionManifest.class);
                manifestLoadedAt = Files.getLastModifiedTime(file).toMillis();
            }
        } catch (Exception ignored) {
        }
        return manifest;
    }

    public static long manifestAgeMillis() {
        return manifestLoadedAt == 0 ? Long.MAX_VALUE : System.currentTimeMillis() - manifestLoadedAt;
    }

    public static List<VersionSummary> versions() {
        VersionManifest m = cachedManifest();
        if (m == null || m.versions == null) {
            return List.of();
        }
        return m.versions;
    }

    public static VersionSummary find(String id) {
        for (VersionSummary v : versions()) {
            if (v.id.equals(id)) {
                return v;
            }
        }
        return null;
    }

    /** Merged version JSON: parent libraries and arguments applied, client jar from parent. */
    public static synchronized VersionJson merged(String id) throws IOException, InterruptedException {
        VersionJson cached = mergedCache.get(id);
        if (cached != null) {
            return cached;
        }
        VersionJson raw = detail(id);
        VersionJson result = raw;
        if (raw.inheritsFrom != null && !raw.inheritsFrom.isBlank()) {
            VersionJson parent = merged(raw.inheritsFrom);
            result = merge(parent, raw);
        }
        mergedCache.put(id, result);
        return result;
    }

    private static VersionJson merge(VersionJson parent, VersionJson child) {
        VersionJson out = new VersionJson();
        out.id = child.id;
        out.type = child.type != null ? child.type : parent.type;
        out.mainClass = child.mainClass != null ? child.mainClass : parent.mainClass;
        out.inheritsFrom = null;
        out.jar = child.jar != null ? child.jar : parent.id;
        out.assets = child.assets != null ? child.assets : parent.assets;
        out.assetIndex = child.assetIndex != null ? child.assetIndex : parent.assetIndex;
        out.downloads = child.downloads != null && child.downloads.client != null ? child.downloads : parent.downloads;
        out.javaVersion = child.javaVersion != null ? child.javaVersion : parent.javaVersion;
        out.logging = child.logging != null ? child.logging : parent.logging;
        out.releaseTime = child.releaseTime != null ? child.releaseTime : parent.releaseTime;
        out.minecraftArguments = child.minecraftArguments != null ? child.minecraftArguments : parent.minecraftArguments;
        out.libraries = new ArrayList<>();
        if (parent.libraries != null) {
            out.libraries.addAll(parent.libraries);
        }
        if (child.libraries != null) {
            out.libraries.addAll(child.libraries);
        }
        out.libraries = dedupe(out.libraries);
        out.arguments = new VersionJson.Arguments();
        out.arguments.game = new ArrayList<>();
        out.arguments.jvm = new ArrayList<>();
        if (parent.arguments != null) {
            if (parent.arguments.game != null) {
                out.arguments.game.addAll(parent.arguments.game);
            }
            if (parent.arguments.jvm != null) {
                out.arguments.jvm.addAll(parent.arguments.jvm);
            }
        }
        if (child.arguments != null) {
            if (child.arguments.game != null) {
                out.arguments.game.addAll(child.arguments.game);
            }
            if (child.arguments.jvm != null) {
                out.arguments.jvm.addAll(child.arguments.jvm);
            }
        }
        return out;
    }

    /**
     * One jar per library. A loader can ship a newer copy of a jar than the game does,
     * so the later entry (the child) wins.
     */
    private static List<VersionJson.Library> dedupe(List<VersionJson.Library> libraries) {
        java.util.LinkedHashMap<String, VersionJson.Library> map = new java.util.LinkedHashMap<>();
        for (VersionJson.Library lib : libraries) {
            if (lib == null) {
                continue;
            }
            // group:artifact:version shares a key; natives jars with a classifier
            // (group:artifact:version:natives-windows) must keep their own entry.
            String key = lib.name == null ? "" : lib.name;
            String[] parts = key.split(":");
            if (parts.length == 3) {
                key = parts[0] + ":" + parts[1];
            }
            if (map.containsKey(key)) {
                map.remove(key);
            }
            map.put(key, lib);
        }
        return new ArrayList<>(map.values());
    }

    /** Raw (not merged) version JSON, from disk cache or Mojang. */
    public static synchronized VersionJson detail(String id) throws IOException, InterruptedException {
        VersionJson cached = detailCache.get(id);
        if (cached != null) {
            return cached;
        }
        Path file = jsonPath(id);
        if (Files.exists(file)) {
            try {
                VersionJson json = Json.read(file, VersionJson.class);
                if (json != null) {
                    detailCache.put(id, json);
                    return json;
                }
            } catch (Exception e) {
                Logs.get().warn("Bad version JSON {}: {}", id, e.toString());
            }
        }
        VersionSummary summary = find(id);
        if (summary == null) {
            VersionManifest m = manifest();
            for (VersionSummary v : m.versions) {
                if (v.id.equals(id)) {
                    summary = v;
                    break;
                }
            }
        }
        if (summary == null) {
            throw new IOException("Unknown version: " + id);
        }
        String body = Net.getString(summary.url);
        VersionJson json = Json.GSON.fromJson(body, VersionJson.class);
        if (json == null) {
            throw new IOException("Empty version JSON for " + id);
        }
        Files.createDirectories(file.getParent());
        Fs.writeText(file, body);
        detailCache.put(id, json);
        return json;
    }

    public static synchronized void putDetail(String id, VersionJson json) {
        detailCache.put(id, json);
        mergedCache.remove(id);
    }

    public static synchronized void saveProfileJson(String id, String body) throws IOException {
        Path file = jsonPath(id);
        Files.createDirectories(file.getParent());
        Fs.writeText(file, body);
        detailCache.remove(id);
        mergedCache.remove(id);
    }

    public static Path dir(String id) {
        return Dirs.versions().resolve(id);
    }

    public static Path jsonPath(String id) {
        return dir(id).resolve(id + ".json");
    }

    public static Path clientJar(String id) {
        return dir(id).resolve(id + ".jar");
    }

    public static Path libraryFile(String relativePath) {
        return Dirs.libraries().resolve(relativePath);
    }

    public static boolean clientInstalled(String id) {
        return Files.exists(clientJar(id)) && Files.exists(jsonPath(id));
    }

    public static List<String> localVersions() {
        List<String> ids = new ArrayList<>();
        if (!Files.isDirectory(Dirs.versions())) {
            return ids;
        }
        try (var list = Files.list(Dirs.versions())) {
            list.filter(Files::isDirectory)
                    .filter(d -> Files.exists(d.resolve(d.getFileName() + ".json")))
                    .forEach(d -> ids.add(d.getFileName().toString()));
        } catch (IOException ignored) {
        }
        ids.sort(Comparator.naturalOrder());
        return ids;
    }

    public static String latestRelease() {
        VersionManifest m = cachedManifest();
        if (m != null && m.latest != null && m.latest.release != null) {
            return m.latest.release;
        }
        for (VersionSummary v : versions()) {
            if ("release".equals(v.type)) {
                return v.id;
            }
        }
        return FALLBACK_RELEASES.isEmpty() ? "" : FALLBACK_RELEASES.get(0);
    }

    public static List<String> releases() {
        return versions().stream().filter(v -> "release".equals(v.type)).map(v -> v.id).toList();
    }

    /**
     * Releases for a dropdown. Always returns items, even before the manifest is cached,
     * so the version menu is never empty. The user can also type any version id.
     */
    public static List<String> releaseOptions(int limit) {
        List<String> all = new ArrayList<>(releases());
        for (String fallback : FALLBACK_RELEASES) {
            if (!all.contains(fallback)) {
                all.add(fallback);
            }
        }
        return all.subList(0, Math.min(limit, all.size()));
    }

    public static final List<String> FALLBACK_RELEASES = List.of(
            "26.4", "1.21.8", "1.21.5", "1.21.4", "1.21.1", "1.20.6", "1.20.1",
            "1.19.4", "1.18.2", "1.17.1", "1.16.5", "1.15.2", "1.12.2", "1.8.9");

    /** Create a launcher_profiles.json so Forge/NeoForge installers accept our folder. */
    public static void ensureLauncherProfiles() {
        Path file = Dirs.of("launcher_profiles.json");
        if (Files.exists(file)) {
            return;
        }
        String json = """
                {
                  "profiles": {},
                  "settings": {"enableSnapshots": true, "keepLauncherOpen": true},
                  "version": 3
                }
                """;
        try {
            Fs.writeText(file, json);
        } catch (IOException ignored) {
        }
    }
}
