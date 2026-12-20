package io.lumen.launcher.versions;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Fs;
import io.lumen.launcher.core.Json;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.core.Net;
import io.lumen.launcher.download.Downloader;
import io.lumen.launcher.download.Progress;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Installs Fabric, Quilt, Forge, NeoForge and points modded profiles at them. */
public final class Loaders {
    public record LoaderVersion(String version, boolean stable) {
    }

    private Loaders() {
    }

    public static List<LoaderVersion> fabricVersions() throws Exception {
        return parseVersions("https://meta.fabricmc.net/v2/versions/loader");
    }

    public static List<LoaderVersion> quiltVersions() throws Exception {
        return parseVersions("https://meta.quiltmc.org/v3/versions/loader");
    }

    private static List<LoaderVersion> parseVersions(String url) throws Exception {
        JsonArray arr = Net.getJson(url, 12).getAsJsonArray();
        List<LoaderVersion> list = new ArrayList<>();
        // The version list is flat, but some endpoints nest the loader object. Accept both.
        for (JsonElement e : arr) {
            if (!e.isJsonObject()) {
                continue;
            }
            JsonObject entry = e.getAsJsonObject();
            JsonObject o = entry;
            JsonElement nested = entry.get("loader");
            if (nested != null && nested.isJsonObject()) {
                o = nested.getAsJsonObject();
            }
            if (!o.has("version")) {
                continue;
            }
            list.add(new LoaderVersion(o.get("version").getAsString(),
                    o.has("stable") && o.get("stable").getAsBoolean()));
        }
        return list;
    }

    /** Game versions that Fabric has a build for, newest first. */
    public static List<String> fabricGameVersions() throws Exception {
        List<String> out = new ArrayList<>();
        for (JsonElement e : Net.getJson("https://meta.fabricmc.net/v2/versions/game", 12).getAsJsonArray()) {
            if (e.isJsonObject() && e.getAsJsonObject().has("version")) {
                out.add(e.getAsJsonObject().get("version").getAsString());
            }
        }
        return out;
    }

    /** Creates a Fabric version JSON that inherits from the given game version. */
    public static String installFabric(String gameVersion, String loaderVersion) throws Exception {
        List<String> supported = fabricGameVersions();
        if (!supported.contains(gameVersion)) {
            String newest = supported.isEmpty() ? "the latest release" : supported.get(0);
            throw new Exception("Fabric does not have a build for Minecraft " + gameVersion
                    + " yet. Pick another version (for example " + newest
                    + ") or use Forge or NeoForge.");
        }
        if (loaderVersion == null || loaderVersion.isBlank()) {
            List<LoaderVersion> versions = fabricVersions();
            loaderVersion = versions.isEmpty() ? null : versions.get(0).version();
            if (loaderVersion == null) {
                throw new Exception("Fabric has no loader for " + gameVersion);
            }
        }
        String id = "fabric-loader-" + loaderVersion + "-" + gameVersion;
        String url = "https://meta.fabricmc.net/v2/versions/loader/" + gameVersion + "/"
                + loaderVersion + "/profile/json";
        String body = Net.getString(url);
        VersionService.saveProfileJson(id, body);
        Logs.get().info("Installed Fabric profile {}", id);
        return id;
    }

    public static String installQuilt(String gameVersion, String loaderVersion) throws Exception {
        if (loaderVersion == null || loaderVersion.isBlank()) {
            List<LoaderVersion> versions = quiltVersions();
            loaderVersion = versions.isEmpty() ? null : versions.get(0).version();
            if (loaderVersion == null) {
                throw new Exception("Quilt has no loader version right now. Try Fabric instead.");
            }
        }
        String id = "quilt-loader-" + loaderVersion + "-" + gameVersion;
        String url = "https://meta.quiltmc.org/v3/versions/loader/" + gameVersion + "/"
                + loaderVersion + "/profile/json";
        VersionService.saveProfileJson(id, Net.getString(url));
        return id;
    }

    public static List<String> forgeVersions(String gameVersion) throws Exception {
        List<String> out = new ArrayList<>();
        JsonObject promos = Net.getJson("https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json",
                12).getAsJsonObject().getAsJsonObject("promos");
        for (String key : List.of(gameVersion + "-recommended", gameVersion + "-latest")) {
            if (promos.has(key)) {
                String v = promos.get(key).getAsString();
                if (!out.contains(v)) {
                    out.add(v);
                }
            }
        }
        return out;
    }

    /** Runs the official Forge installer into the launcher data folder. */
    public static String installForge(String gameVersion, Progress progress) throws Exception {
        List<String> versions = forgeVersions(gameVersion);
        if (versions.isEmpty()) {
            throw new Exception("No Forge build for " + gameVersion);
        }
        String forge = versions.get(0);
        String full = gameVersion + "-" + forge;
        String id = "forge-" + full;
        Path installer = Dirs.cache().resolve(id + "-installer.jar");
        download(installer, "https://maven.minecraftforge.net/net/minecraftforge/forge/" + full
                + "/forge-" + full + "-installer.jar", progress, "Forge installer");
        VersionService.ensureLauncherProfiles();
        runInstaller(installer, id);
        return id;
    }

    public static List<String> neoforgeVersions(String gameVersion) throws Exception {
        String prefix = gameVersion.startsWith("1.") ? gameVersion.substring(2) : gameVersion;
        String xml = Net.getString("https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml");
        List<String> out = new ArrayList<>();
        for (String part : xml.split("<version>")) {
            String v = part.split("</version>")[0];
            if (v.startsWith(prefix + ".") && !v.contains("beta")) {
                out.add(v);
            }
        }
        if (out.isEmpty()) {
            throw new Exception("No NeoForge build for " + gameVersion);
        }
        return out;
    }

    public static String installNeoForge(String gameVersion, Progress progress) throws Exception {
        List<String> versions = neoforgeVersions(gameVersion);
        String best = versions.get(versions.size() - 1);
        Path installer = Dirs.cache().resolve("neoforge-" + best + "-installer.jar");
        download(installer, "https://maven.neoforged.net/releases/net/neoforged/neoforge/" + best
                + "/neoforge-" + best + "-installer.jar", progress, "NeoForge installer");
        VersionService.ensureLauncherProfiles();
        runInstaller(installer, "neoforge-" + best);
        return "neoforge-" + best;
    }

    public static String installOptiFine(String gameVersion) throws Exception {
        throw new Exception("OptiFine does not support automatic install. Download OptiFine for "
                + gameVersion + " from optifine.net, then drag the jar onto the launcher.");
    }

    private static void download(Path dest, String url, Progress progress, String name) throws Exception {
        Downloader.Result r = Downloader.downloadAll(List.of(new Downloader.Job(name, url, dest, null, 0)),
                progress, () -> false, 1);
        if (!r.ok()) {
            throw new Exception(name + " download failed: " + (r.errors.isEmpty() ? "?" : r.errors.get(0)));
        }
    }

    private static void runInstaller(Path installer, String expectedId) throws Exception {
        String javaExe = ProcessHandle.current().info().command().orElse("java");
        ProcessBuilder pb = new ProcessBuilder(javaExe, "-jar", installer.toString(),
                "--installClient", Dirs.root().toString());
        pb.directory(Dirs.cache().toFile());
        pb.redirectErrorStream(true);
        Process p = pb.start();
        String output = new String(p.getInputStream().readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        if (!p.waitFor(10, java.util.concurrent.TimeUnit.MINUTES)) {
            throw new Exception("The loader installer took too long.");
        }
        if (p.exitValue() != 0) {
            throw new Exception("The loader installer failed (exit " + p.exitValue() + "): "
                    + output.substring(Math.max(0, output.length() - 400)));
        }
        if (!Files.exists(VersionService.jsonPath(expectedId))) {
            List<String> local = VersionService.localVersions();
            Logs.get().warn("Installer finished but {} is missing. Local versions: {}", expectedId, local);
        }
    }

    public static boolean available() {
        return Net.isOnline();
    }

    static Path safe(Path p) {
        return p.toAbsolutePath().normalize();
    }
}
