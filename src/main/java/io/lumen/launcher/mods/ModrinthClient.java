package io.lumen.launcher.mods;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.lumen.launcher.core.Json;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.core.Net;
import io.lumen.launcher.download.Downloader;
import io.lumen.launcher.download.Progress;
import io.lumen.launcher.profiles.Profile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Modrinth search, version listing and one click install with dependencies. */
public final class ModrinthClient {
    private static final String API = "https://api.modrinth.com/v2";

    public record Project(String id, String slug, String title, String description, String iconUrl,
                          long downloads, String author, String projectType) {
    }

    public record VersionFile(String url, String filename, String sha1, long size) {
    }

    public record FileVersion(String id, String name, String versionNumber, List<String> gameVersions,
                              List<String> loaders, VersionFile file) {
    }

    public record Dependency(String projectId, String projectTitle, String versionId, String type) {
    }

    private ModrinthClient() {
    }

    public static List<Project> search(String query, String projectType, String loader, String gameVersion, int limit)
            throws Exception {
        List<List<String>> facets = new ArrayList<>();
        facets.add(List.of("project_type:" + (projectType == null ? "mod" : projectType)));
        if (loader != null && !loader.isBlank() && !"vanilla".equals(loader) && !"all".equals(loader)) {
            facets.add(List.of("categories:" + loader));
        }
        if (gameVersion != null && !gameVersion.isBlank()) {
            facets.add(List.of("versions:" + gameVersion));
        }
        String url = API + "/search?limit=" + Math.max(1, Math.min(50, limit))
                + "&index=relevance&query=" + java.net.URLEncoder.encode(query == null ? "" : query,
                java.nio.charset.StandardCharsets.UTF_8)
                + "&facets=" + java.net.URLEncoder.encode(Json.GSON.toJson(facets),
                java.nio.charset.StandardCharsets.UTF_8);
        JsonObject res = Net.getJson(url, 12).getAsJsonObject();
        List<Project> projects = new ArrayList<>();
        for (JsonElement e : res.getAsJsonArray("hits")) {
            JsonObject h = e.getAsJsonObject();
            projects.add(new Project(str(h, "project_id"), str(h, "slug"), str(h, "title"),
                    str(h, "description"), str(h, "icon_url"),
                    h.has("downloads") ? h.get("downloads").getAsLong() : 0, str(h, "author"), projectType));
        }
        return projects;
    }

    public static List<FileVersion> versions(String projectId, String loader, String gameVersion) throws Exception {
        StringBuilder url = new StringBuilder(API).append("/project/").append(projectId).append("/version?");
        if (gameVersion != null && !gameVersion.isBlank()) {
            url.append("game_versions=").append(java.net.URLEncoder.encode("[\"" + gameVersion + "\"]",
                    java.nio.charset.StandardCharsets.UTF_8)).append('&');
        }
        if (loader != null && !loader.isBlank() && !"vanilla".equals(loader) && !"all".equals(loader)) {
            url.append("loaders=").append(java.net.URLEncoder.encode("[\"" + loader + "\"]",
                    java.nio.charset.StandardCharsets.UTF_8));
        }
        JsonArray arr = Net.getJson(url.toString(), 12).getAsJsonArray();
        List<FileVersion> versions = new ArrayList<>();
        for (JsonElement e : arr) {
            JsonObject v = e.getAsJsonObject();
            JsonArray files = v.getAsJsonArray("files");
            VersionFile file = null;
            for (JsonElement fe : files) {
                JsonObject f = fe.getAsJsonObject();
                if (file == null || (f.has("primary") && f.get("primary").getAsBoolean())) {
                    JsonObject hashes = f.has("hashes") ? f.getAsJsonObject("hashes") : new JsonObject();
                    file = new VersionFile(str(f, "url"), str(f, "filename"), str(hashes, "sha1"),
                            f.has("size") ? f.get("size").getAsLong() : 0);
                    if (f.has("primary") && f.get("primary").getAsBoolean()) {
                        break;
                    }
                }
            }
            if (file == null) {
                continue;
            }
            List<String> gv = new ArrayList<>();
            for (JsonElement g : v.getAsJsonArray("game_versions")) {
                gv.add(g.getAsString());
            }
            List<String> loaders = new ArrayList<>();
            for (JsonElement l : v.getAsJsonArray("loaders")) {
                loaders.add(l.getAsString());
            }
            versions.add(new FileVersion(str(v, "id"), str(v, "name"), str(v, "version_number"),
                    gv, loaders, file));
        }
        return versions;
    }

    public static List<Dependency> dependencies(String projectId, String versionId) throws Exception {
        List<Dependency> deps = new ArrayList<>();
        JsonObject project = Net.getJson(API + "/project/" + projectId, 10).getAsJsonObject();
        String title = str(project, "title");
        JsonArray versions = Net.getJson(API + "/project/" + projectId + "/version", 12).getAsJsonArray();
        for (JsonElement e : versions) {
            JsonObject v = e.getAsJsonObject();
            if (!versionId.equals(str(v, "id"))) {
                continue;
            }
            if (v.has("dependencies")) {
                for (JsonElement de : v.getAsJsonArray("dependencies")) {
                    JsonObject d = de.getAsJsonObject();
                    String type = str(d, "dependency_type");
                    String depProject = str(d, "project_id");
                    if (depProject.isBlank() || !("required".equals(type) || "embedded".equals(type))) {
                        continue;
                    }
                    deps.add(new Dependency(depProject, "", str(d, "version_id"), type));
                }
            }
            break;
        }
        return deps;
    }

    /** Install one project into the profile, plus required dependencies. Returns installed file names. */
    public static List<String> install(Profile profile, String projectId, String projectType,
                                       Progress progress) throws Exception {
        List<String> installed = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        installRecursive(profile, projectId, projectType, progress, installed, seen, 0);
        return installed;
    }

    private static void installRecursive(Profile profile, String projectId, String projectType,
                                         Progress progress, List<String> installed, Set<String> seen,
                                         int depth) throws Exception {
        if (depth > 3 || !seen.add(projectId)) {
            return;
        }
        String loader = "resourcepack".equals(projectType) || "shader".equals(projectType)
                ? null : profile.loader;
        List<FileVersion> versions = versions(projectId, loader, profile.versionId);
        if (versions.isEmpty()) {
            throw new Exception("No version matches " + profile.versionId
                    + (loader == null ? "" : " / " + loader));
        }
        FileVersion pick = versions.get(0);
        Path folder = switch (projectType == null ? "mod" : projectType) {
            case "resourcepack" -> profile.resourcePacksDir();
            case "shader" -> profile.shaderPacksDir();
            default -> profile.modsDir();
        };
        Files.createDirectories(folder);
        Path dest = folder.resolve(pick.file().filename());
        if (!Files.exists(dest)) {
            Downloader.Job job = new Downloader.Job(pick.file().filename(), pick.file().url(), dest,
                    pick.file().sha1(), pick.file().size());
            Downloader.Result result = Downloader.downloadAll(List.of(job), progress, () -> false, 2);
            if (!result.ok()) {
                throw new Exception(result.errors.isEmpty() ? "Download failed" : result.errors.get(0));
            }
            installed.add(pick.file().filename());
            Logs.get().info("Installed {} {}", projectId, pick.file().filename());
        }
        if ("mod".equals(projectType) || projectType == null) {
            for (Dependency dep : dependencies(projectId, pick.id())) {
                installRecursive(profile, dep.projectId(), "mod", progress, installed, seen, depth + 1);
            }
        }
    }

    private static String str(JsonObject o, String key) {
        try {
            return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
        } catch (Exception e) {
            return "";
        }
    }
}
