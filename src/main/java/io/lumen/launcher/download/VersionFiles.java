package io.lumen.launcher.download;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Fs;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.launch.RuleEvaluator;
import io.lumen.launcher.model.VersionJson;
import io.lumen.launcher.versions.VersionService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** Builds the file list for one version and installs/repairs it. */
public final class VersionFiles {
    public record NativeJar(Path jar, List<String> excludes, String name) {
    }

    private VersionFiles() {
    }

    public static String nativesClassifier() {
        String os = RuleEvaluator.osName();
        String arch = RuleEvaluator.osArch();
        if ("windows".equals(os)) {
            return "arm64".equals(arch) ? "natives-windows-arm64" : "natives-windows";
        }
        if ("osx".equals(os)) {
            return "arm64".equals(arch) ? "natives-macos-arm64" : "natives-macos";
        }
        return "arm64".equals(arch) ? "natives-linux-arm64" : "natives-linux";
    }

    public static Path clientJar(String id) {
        return VersionService.clientJar(id);
    }

    /** Classpath in launch order: client jar first, then libraries. */
    public static List<Path> classpath(VersionJson v, String id) {
        LinkedHashSet<Path> paths = new LinkedHashSet<>();
        paths.add(clientJar(id));
        for (VersionJson.Library lib : v.libraries) {
            if (!RuleEvaluator.allowed(lib.rules)) {
                continue;
            }
            VersionJson.Artifact artifact = artifactOf(lib);
            if (artifact == null) {
                continue;
            }
            paths.add(VersionService.libraryFile(pathOf(lib, artifact)));
        }
        return new ArrayList<>(paths);
    }

    public static VersionJson.Artifact artifactOf(VersionJson.Library lib) {
        if (lib.downloads != null && lib.downloads.artifact != null) {
            return lib.downloads.artifact;
        }
        // Fabric and Quilt profiles only give a maven name, a base url and a sha1.
        if (lib.name != null && lib.name.split(":").length >= 3 && lib.natives == null) {
            VersionJson.Artifact art = new VersionJson.Artifact();
            art.path = VersionJson.mavenPath(lib.name);
            String base = lib.url == null || lib.url.isBlank() ? VersionService.LIBS_BASE : lib.url;
            if (!base.endsWith("/")) {
                base = base + "/";
            }
            art.url = base + art.path;
            art.sha1 = lib.sha1;
            art.size = lib.size;
            return art;
        }
        return null;
    }

    public static String pathOf(VersionJson.Library lib, VersionJson.Artifact artifact) {
        if (artifact.path != null && !artifact.path.isBlank()) {
            return artifact.path;
        }
        return VersionJson.mavenPath(lib.name);
    }

    public static List<NativeJar> nativeJars(VersionJson v) {
        List<NativeJar> out = new ArrayList<>();
        String classifier = nativesClassifier();
        for (VersionJson.Library lib : v.libraries) {
            if (!RuleEvaluator.allowed(lib.rules) || lib.natives == null) {
                continue;
            }
            String key = lib.natives.get(osKey());
            if (key == null) {
                key = classifier;
            }
            VersionJson.Artifact art = null;
            if (lib.downloads != null && lib.downloads.classifiers != null) {
                art = lib.downloads.classifiers.get(key);
                if (art == null) {
                    art = lib.downloads.classifiers.get(classifier);
                }
            }
            if (art != null) {
                out.add(new NativeJar(VersionService.libraryFile(pathOf(lib, art)),
                        lib.extract != null && lib.extract.exclude != null ? lib.extract.exclude : List.of(),
                        lib.name));
            }
        }
        return out;
    }

    private static String osKey() {
        return RuleEvaluator.osName();
    }

    public static List<Downloader.Job> downloadJobs(VersionJson v, String id) {
        Map<Path, Downloader.Job> jobs = new LinkedHashMap<>();
        if (v.downloads != null && v.downloads.client != null && v.downloads.client.url != null) {
            VersionJson.Artifact c = v.downloads.client;
            jobs.put(clientJar(id), new Downloader.Job(id + ".jar", c.url, clientJar(id), c.sha1, c.size));
        }
        for (VersionJson.Library lib : v.libraries) {
            if (!RuleEvaluator.allowed(lib.rules)) {
                continue;
            }
            VersionJson.Artifact art = artifactOf(lib);
            if (art != null) {
                String path = pathOf(lib, art);
                Path dest = VersionService.libraryFile(path);
                String url = art.url != null ? art.url : VersionService.LIBS_BASE + path;
                jobs.putIfAbsent(dest, new Downloader.Job(lib.name, url, dest, art.sha1, art.size));
            }
            if (lib.natives != null && lib.downloads != null && lib.downloads.classifiers != null) {
                String classifier = lib.natives.getOrDefault(osKey(), nativesClassifier());
                VersionJson.Artifact nativesArt = lib.downloads.classifiers.get(classifier);
                if (nativesArt != null) {
                    String path = pathOf(lib, nativesArt);
                    Path dest = VersionService.libraryFile(path);
                    String url = nativesArt.url != null ? nativesArt.url : VersionService.LIBS_BASE + path;
                    jobs.putIfAbsent(dest, new Downloader.Job(lib.name + " natives", url, dest,
                            nativesArt.sha1, nativesArt.size));
                }
            }
        }
        if (v.assetIndex != null && v.assetIndex.url != null && v.assetIndex.id != null) {
            Path dest = Assets.indexFile(v.assetIndex.id);
            jobs.putIfAbsent(dest, new Downloader.Job("asset index " + v.assetIndex.id,
                    v.assetIndex.url, dest, v.assetIndex.sha1, v.assetIndex.size));
        }
        if (v.logging != null && v.logging.client != null && v.logging.client.file != null
                && v.logging.client.file.url != null) {
            VersionJson.LoggingFile f = v.logging.client.file;
            Path dest = Dirs.assets().resolve("log_configs").resolve(f.id == null ? "client.xml" : f.id);
            jobs.putIfAbsent(dest, new Downloader.Job("logging config", f.url, dest, f.sha1, f.size));
        }
        return new ArrayList<>(jobs.values());
    }

    /** Download, verify and unpack everything a version needs. Never touches the UI thread. */
    public static void install(VersionJson v, String id, Progress progress, int threads,
                               BooleanSupplier cancelled) throws IOException {
        Dirs.ensure(Dirs.versions());
        Dirs.ensure(Dirs.libraries());
        Dirs.ensure(Dirs.assetObjects());

        List<Downloader.Job> base = downloadJobs(v, id);
        Downloader.Result result = Downloader.downloadAll(base, progress, cancelled, threads);
        if (result.cancelled) {
            throw new IOException("Cancelled");
        }
        if (!result.errors.isEmpty()) {
            throw new IOException("Some files did not download: " + result.errors.get(0));
        }

        String indexId = Assets.indexOf(v);
        if (indexId != null) {
            Assets.clearCache(indexId);
            progress.stage = "Assets (" + indexId + ")";
            List<Downloader.Job> objects = Assets.objectJobs(indexId);
            Downloader.Result assetResult = Downloader.downloadAll(objects, progress, cancelled, threads);
            if (!assetResult.errors.isEmpty()) {
                throw new IOException("Some assets did not download: " + assetResult.errors.get(0));
            }
            Assets.buildVirtual(indexId);
        }
        extractNatives(v, id);
        progress.finished = true;
    }

    public static void extractNatives(VersionJson v, String id) {
        Path dir = Dirs.natives(id);
        try {
            Fs.deleteTree(dir);
            Files.createDirectories(dir);
        } catch (IOException e) {
            Logs.get().warn("Cannot clear natives folder: {}", e.toString());
            return;
        }
        for (NativeJar nativeJar : nativeJars(v)) {
            if (!Files.exists(nativeJar.jar())) {
                continue;
            }
            try {
                Fs.unzip(nativeJar.jar(), dir, name -> {
                    String lower = name.toLowerCase(Locale.ROOT);
                    if (!(lower.endsWith(".dll") || lower.endsWith(".so") || lower.endsWith(".dylib"))) {
                        return false;
                    }
                    for (String exclude : nativeJar.excludes()) {
                        if (exclude != null && !exclude.isBlank() && name.startsWith(exclude)) {
                            return false;
                        }
                    }
                    return !name.startsWith("META-INF/");
                });
            } catch (IOException e) {
                Logs.get().warn("Cannot extract natives from {}: {}", nativeJar.name(), e.toString());
            }
        }
        // Flatten any nested native folder so java.library.path finds the DLLs.
        try (var walk = Files.walk(dir)) {
            for (Path p : walk.filter(Files::isRegularFile).toList()) {
                Path parent = p.getParent();
                if (!parent.equals(dir)) {
                    Path target = dir.resolve(p.getFileName());
                    if (!Files.exists(target)) {
                        Files.move(p, target);
                    }
                }
            }
        } catch (IOException ignored) {
        }
    }

    /** Quick check that the main files of an installed version are present. */
    public static boolean readyToLaunch(VersionJson v, String id) {
        if (!Files.exists(clientJar(id))) {
            return false;
        }
        for (VersionJson.Library lib : v.libraries) {
            if (!RuleEvaluator.allowed(lib.rules)) {
                continue;
            }
            VersionJson.Artifact art = artifactOf(lib);
            if (art != null && !Files.exists(VersionService.libraryFile(pathOf(lib, art)))) {
                return false;
            }
        }
        return true;
    }
}
