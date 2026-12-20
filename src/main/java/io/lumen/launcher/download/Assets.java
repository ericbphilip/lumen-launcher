package io.lumen.launcher.download;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Json;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.versions.VersionService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Asset index parsing, object download jobs and legacy virtual assets. */
public final class Assets {
    private static final Map<String, AssetIndexJson> CACHE = new HashMap<>();

    private Assets() {
    }

    public static class AssetIndexJson {
        public Map<String, AssetObject> objects = new HashMap<>();
        public boolean virtual;
        public boolean map_to_resources;
    }

    public static class AssetObject {
        public String hash;
        public long size;
    }

    public static Path indexFile(String indexId) {
        return Dirs.assetIndexes().resolve(indexId + ".json");
    }

    public static Path objectFile(String hash) {
        if (hash == null || hash.length() < 2) {
            return Dirs.assetObjects().resolve("unknown");
        }
        return Dirs.assetObjects().resolve(hash.substring(0, 2)).resolve(hash);
    }

    public static synchronized AssetIndexJson index(String indexId) {
        AssetIndexJson cached = CACHE.get(indexId);
        if (cached != null) {
            return cached;
        }
        Path file = indexFile(indexId);
        if (!Files.exists(file)) {
            return null;
        }
        try {
            AssetIndexJson parsed = Json.read(file, AssetIndexJson.class);
            if (parsed != null) {
                CACHE.put(indexId, parsed);
            }
            return parsed;
        } catch (IOException e) {
            Logs.get().warn("Bad asset index {}: {}", indexId, e.toString());
            return null;
        }
    }

    public static void clearCache(String indexId) {
        CACHE.remove(indexId);
    }

    public static List<Downloader.Job> objectJobs(String indexId) {
        List<Downloader.Job> jobs = new ArrayList<>();
        AssetIndexJson index = index(indexId);
        if (index == null || index.objects == null) {
            return jobs;
        }
        for (Map.Entry<String, AssetObject> e : index.objects.entrySet()) {
            AssetObject obj = e.getValue();
            if (obj == null || obj.hash == null) {
                continue;
            }
            Path dest = objectFile(obj.hash);
            String url = VersionService.ASSETS_BASE + obj.hash.substring(0, 2) + "/" + obj.hash;
            jobs.add(new Downloader.Job("asset " + e.getKey(), url, dest, obj.hash, obj.size));
        }
        return jobs;
    }

    public static long totalSize(String indexId) {
        AssetIndexJson index = index(indexId);
        if (index == null || index.objects == null) {
            return 0;
        }
        return index.objects.values().stream().mapToLong(o -> o.size).sum();
    }

    public static int missingObjects(String indexId) {
        AssetIndexJson index = index(indexId);
        if (index == null || index.objects == null) {
            return 0;
        }
        int missing = 0;
        for (AssetObject obj : index.objects.values()) {
            if (obj != null && obj.hash != null && !Files.exists(objectFile(obj.hash))) {
                missing++;
            }
        }
        return missing;
    }

    /** Legacy versions (pre 1.7) read assets from a virtual folder keyed by file name. */
    public static void buildVirtual(String indexId) {
        AssetIndexJson index = index(indexId);
        if (index == null || !index.virtual) {
            return;
        }
        Path virtualDir = Dirs.assets().resolve("virtual").resolve(indexId);
        for (Map.Entry<String, AssetObject> e : index.objects.entrySet()) {
            Path src = objectFile(e.getValue().hash);
            Path dst = virtualDir.resolve(e.getKey());
            try {
                if (!Files.exists(src)) {
                    continue;
                }
                Files.createDirectories(dst.getParent());
                if (!Files.exists(dst)) {
                    try {
                        Files.createLink(dst, src);
                    } catch (Exception linkFailed) {
                        Files.copy(src, dst);
                    }
                }
            } catch (IOException ex) {
                Logs.get().debug("Cannot build virtual asset {}: {}", e.getKey(), ex.toString());
            }
        }
    }

    public static String indexOf(io.lumen.launcher.model.VersionJson v) {
        if (v.assetIndex != null && v.assetIndex.id != null) {
            return v.assetIndex.id;
        }
        return v.assets;
    }

    static String readIndexText(String indexId) throws IOException {
        return Files.readString(indexFile(indexId), StandardCharsets.UTF_8);
    }
}
