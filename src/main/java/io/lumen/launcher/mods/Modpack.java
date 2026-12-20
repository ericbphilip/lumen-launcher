package io.lumen.launcher.mods;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.lumen.launcher.core.Fs;
import io.lumen.launcher.core.Json;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.download.Downloader;
import io.lumen.launcher.download.Progress;
import io.lumen.launcher.profiles.Profile;
import io.lumen.launcher.profiles.ProfileStore;
import io.lumen.launcher.versions.Loaders;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Modrinth .mrpack import and export. */
public final class Modpack {
    private Modpack() {
    }

    public record ImportResult(Profile profile, int files, List<String> errors) {
    }

    public static ImportResult importMrpack(Path zipFile, String name, Progress progress) throws Exception {
        JsonObject index;
        try (ZipFile zf = new ZipFile(zipFile.toFile())) {
            ZipEntry entry = zf.getEntry("modrinth.index.json");
            if (entry == null) {
                throw new IOException("This is not a Modrinth modpack (.mrpack).");
            }
            index = Json.GSON.fromJson(new InputStreamReader(zf.getInputStream(entry), StandardCharsets.UTF_8),
                    JsonObject.class);
        }
        JsonObject deps = index.has("dependencies") ? index.getAsJsonObject("dependencies") : new JsonObject();
        String mc = deps.has("minecraft") ? deps.get("minecraft").getAsString() : "";
        String loader = "vanilla";
        String versionId = mc;
        if (deps.has("fabric-loader")) {
            versionId = Loaders.installFabric(mc, deps.get("fabric-loader").getAsString());
            loader = "fabric";
        } else if (deps.has("quilt-loader")) {
            versionId = Loaders.installQuilt(mc, deps.get("quilt-loader").getAsString());
            loader = "quilt";
        } else if (deps.has("forge")) {
            versionId = Loaders.installForge(mc, progress);
            loader = "forge";
        } else if (deps.has("neoforge")) {
            versionId = Loaders.installNeoForge(mc, progress);
            loader = "neoforge";
        }
        String packName = name != null && !name.isBlank() ? name
                : index.has("name") ? index.get("name").getAsString() : zipFile.getFileName().toString();
        Profile profile = ProfileStore.get().create(packName, "modded", versionId, loader);
        int count = 0;
        List<Downloader.Job> jobs = new ArrayList<>();
        if (index.has("files")) {
            for (JsonElement e : index.getAsJsonArray("files")) {
                JsonObject f = e.getAsJsonObject();
                String path = f.get("path").getAsString();
                String url = "";
                if (f.has("downloads") && f.getAsJsonArray("downloads").size() > 0) {
                    url = f.getAsJsonArray("downloads").get(0).getAsString();
                }
                if (url.isBlank()) {
                    continue;
                }
                String sha1 = "";
                long size = 0;
                if (f.has("hashes") && f.getAsJsonObject("hashes").has("sha1")) {
                    sha1 = f.getAsJsonObject("hashes").get("sha1").getAsString();
                }
                if (f.has("fileSize")) {
                    size = f.get("fileSize").getAsLong();
                }
                Path dest = profile.gameDir().resolve(path);
                jobs.add(new Downloader.Job(path, url, dest, sha1, size));
                count++;
            }
        }
        Downloader.Result result = Downloader.downloadAll(jobs, progress, () -> false, 6);
        try (ZipFile zf = new ZipFile(zipFile.toFile())) {
            var entries = zf.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (!e.getName().startsWith("overrides/") || e.isDirectory()) {
                    continue;
                }
                Path out = profile.gameDir().resolve(e.getName().substring("overrides/".length()));
                Files.createDirectories(out.getParent());
                try (InputStream in = zf.getInputStream(e)) {
                    Files.copy(in, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
        } catch (Exception e) {
            Logs.get().warn("Overrides failed: {}", e.toString());
        }
        return new ImportResult(profile, count, result.errors);
    }

    /** Export a profile as an .mrpack (files without public URLs are still listed with hashes). */
    public static Path export(Profile profile, Path target) throws IOException {
        JsonObject index = new JsonObject();
        index.addProperty("formatVersion", 1);
        index.addProperty("game", "minecraft");
        index.addProperty("versionId", "1.0.0");
        index.addProperty("name", profile.name);
        JsonObject deps = new JsonObject();
        deps.addProperty("minecraft", profile.versionId);
        index.add("dependencies", deps);
        JsonArray files = new JsonArray();
        for (Path jar : Fs.list(profile.modsDir(), ".jar")) {
            JsonObject f = new JsonObject();
            f.addProperty("path", "mods/" + jar.getFileName());
            JsonObject hashes = new JsonObject();
            String sha1 = Fs.sha1(jar);
            hashes.addProperty("sha1", sha1 == null ? "" : sha1);
            f.add("hashes", hashes);
            JsonArray downloads = new JsonArray();
            f.add("downloads", downloads);
            f.addProperty("fileSize", Files.size(jar));
            files.add(f);
        }
        index.add("files", files);
        Files.createDirectories(target.getParent());
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(target))) {
            zos.putNextEntry(new ZipEntry("modrinth.index.json"));
            zos.write(Json.GSON.toJson(index).getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            for (String folder : List.of("mods", "config", "resourcepacks", "shaderpacks", "datapacks")) {
                Path dir = profile.gameDir().resolve(folder);
                if (!Files.isDirectory(dir)) {
                    continue;
                }
                try (var walk = Files.walk(dir)) {
                    for (Path p : walk.filter(Files::isRegularFile).toList()) {
                        String rel = "overrides/" + profile.gameDir().relativize(p).toString().replace('\\', '/');
                        zos.putNextEntry(new ZipEntry(rel));
                        Files.copy(p, zos);
                        zos.closeEntry();
                    }
                }
            }
        }
        return target;
    }
}
