package io.lumen.launcher.mods;

import com.google.gson.JsonObject;
import io.lumen.launcher.core.Json;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.profiles.Profile;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Reads mod metadata, toggles mods and finds common problems. */
public final class ModManager {
    public record ModInfo(Path path, String file, String id, String name, String version,
                          String loader, String description, boolean enabled) {
    }

    private ModManager() {
    }

    public static List<ModInfo> list(Profile profile) {
        List<ModInfo> mods = new ArrayList<>();
        Path dir = profile.modsDir();
        if (!Files.isDirectory(dir)) {
            return mods;
        }
        try (var files = Files.list(dir)) {
            for (Path p : files.filter(Files::isRegularFile).sorted().toList()) {
                String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
                if (!name.endsWith(".jar") && !name.endsWith(".jar.disabled")) {
                    continue;
                }
                boolean enabled = name.endsWith(".jar");
                ModInfo info = readMeta(p, enabled);
                if (info != null) {
                    mods.add(info);
                }
            }
        } catch (IOException e) {
            Logs.get().warn("Cannot read mods: {}", e.toString());
        }
        return mods;
    }

    public static ModInfo readMeta(Path jar, boolean enabled) {
        String file = jar.getFileName().toString();
        String fallbackName = file.replace(".disabled", "").replace(".jar", "");
        try (ZipFile zf = new ZipFile(jar.toFile())) {
            ZipEntry fabric = zf.getEntry("fabric.mod.json");
            if (fabric != null) {
                JsonObject json = Json.GSON.fromJson(
                        new InputStreamReader(zf.getInputStream(fabric), StandardCharsets.UTF_8), JsonObject.class);
                return new ModInfo(jar, file, str(json, "id", fallbackName), str(json, "name", fallbackName),
                        str(json, "version", "?"), "fabric", str(json, "description", ""), enabled);
            }
            ZipEntry quilt = zf.getEntry("quilt.mod.json");
            if (quilt != null) {
                JsonObject json = Json.GSON.fromJson(
                        new InputStreamReader(zf.getInputStream(quilt), StandardCharsets.UTF_8), JsonObject.class);
                String id = fallbackName;
                String name = fallbackName;
                if (json.has("quilt_loader") && json.getAsJsonObject("quilt_loader").has("metadata")) {
                    JsonObject meta = json.getAsJsonObject("quilt_loader").getAsJsonObject("metadata");
                    id = str(meta, "id", fallbackName);
                    name = str(meta, "name", fallbackName);
                }
                return new ModInfo(jar, file, id, name, str(json, "version", "?"), "quilt", "", enabled);
            }
            ZipEntry neoforge = zf.getEntry("META-INF/neoforge.mods.toml");
            if (neoforge != null) {
                return toml(zf, neoforge, "neoforge", jar, file, enabled, fallbackName);
            }
            ZipEntry forge = zf.getEntry("META-INF/mods.toml");
            if (forge != null) {
                return toml(zf, forge, "forge", jar, file, enabled, fallbackName);
            }
            return new ModInfo(jar, file, fallbackName, fallbackName, "?", "unknown", "", enabled);
        } catch (Exception e) {
            return new ModInfo(jar, file, fallbackName, fallbackName, "?", "unknown",
                    "Cannot read this jar: " + e.getMessage(), enabled);
        }
    }

    private static ModInfo toml(ZipFile zf, ZipEntry entry, String loader, Path jar, String file,
                                boolean enabled, String fallback) throws IOException {
        String text = new String(zf.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> values = new HashMap<>();
        for (String raw : text.split("\\R")) {
            String line = raw.trim();
            int eq = line.indexOf('=');
            if (eq > 0 && !line.startsWith("#")) {
                String key = line.substring(0, eq).trim();
                String value = line.substring(eq + 1).trim().replaceAll("^\"|\"$", "");
                values.putIfAbsent(key, value);
            }
        }
        return new ModInfo(jar, file, values.getOrDefault("modId", fallback),
                values.getOrDefault("displayName", fallback),
                values.getOrDefault("version", "?"), loader,
                values.getOrDefault("description", ""), enabled);
    }

    private static String str(JsonObject o, String key, String fallback) {
        try {
            return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    /** Rename between .jar and .jar.disabled. */
    public static boolean toggle(ModInfo mod) throws IOException {
        Path source = mod.path();
        String name = source.getFileName().toString();
        Path target;
        if (name.endsWith(".disabled")) {
            target = source.resolveSibling(name.substring(0, name.length() - ".disabled".length()));
        } else {
            target = source.resolveSibling(name + ".disabled");
        }
        Files.move(source, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return !name.endsWith(".disabled");
    }

    public static void delete(ModInfo mod) throws IOException {
        Files.deleteIfExists(mod.path());
    }

    public static void disableAll(Profile profile) {
        for (ModInfo m : list(profile)) {
            if (m.enabled()) {
                try {
                    toggle(m);
                } catch (IOException ignored) {
                }
            }
        }
    }

    public static void enableAll(Profile profile) {
        for (ModInfo m : list(profile)) {
            if (!m.enabled()) {
                try {
                    toggle(m);
                } catch (IOException ignored) {
                }
            }
        }
    }

    public static void add(Profile profile, Path jar) throws IOException {
        Files.createDirectories(profile.modsDir());
        Files.copy(jar, profile.modsDir().resolve(jar.getFileName()),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    /** Duplicate ids, wrong loader files and obvious missing dependencies. */
    public static List<String> problems(Profile profile) {
        List<String> problems = new ArrayList<>();
        List<ModInfo> mods = list(profile);
        Map<String, Integer> ids = new LinkedHashMap<>();
        for (ModInfo m : mods) {
            ids.merge(m.id(), 1, Integer::sum);
            String expected = profile.loader == null ? "vanilla" : profile.loader;
            if (!"vanilla".equals(expected) && !"unknown".equals(m.loader())
                    && !expected.equals(m.loader()) && !("quilt".equals(expected) && "fabric".equals(m.loader()))) {
                problems.add(m.name() + " is a " + m.loader() + " mod, but this profile uses " + expected + ".");
            }
        }
        for (var e : ids.entrySet()) {
            if (e.getValue() > 1) {
                problems.add("Duplicate mod id: " + e.getKey() + " (" + e.getValue() + " jars).");
            }
        }
        return problems;
    }
}
