package io.lumen.launcher.profiles;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Json;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.core.Settings;
import io.lumen.launcher.versions.VersionService;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Persistent profiles and instance templates. */
public final class ProfileStore {
    public List<Profile> profiles = new ArrayList<>();
    public String selectedId = "";

    private static ProfileStore instance;

    private ProfileStore() {
    }

    public static synchronized ProfileStore get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    private static ProfileStore load() {
        ProfileStore store = new ProfileStore();
        try {
            if (Files.exists(Dirs.profilesFile())) {
                ProfileStore loaded = Json.read(Dirs.profilesFile(), ProfileStore.class);
                if (loaded != null) {
                    store = loaded;
                }
            }
        } catch (Exception e) {
            Logs.get().warn("Profiles unreadable: {}", e.toString());
        }
        if (store.profiles == null) {
            store.profiles = new ArrayList<>();
        }
        for (Profile p : store.profiles) {
            p.versionId = p.versionId == null ? "" : p.versionId;
            p.ensureFolders();
        }
        return store;
    }

    public synchronized void save() {
        try {
            Json.write(Dirs.profilesFile(), this);
        } catch (IOException e) {
            Logs.get().error("Cannot save profiles", e);
        }
    }

    public Profile selected() {
        for (Profile p : profiles) {
            if (p.id.equals(selectedId)) {
                return p;
            }
        }
        return profiles.isEmpty() ? null : profiles.get(0);
    }

    public Profile byId(String id) {
        for (Profile p : profiles) {
            if (p.id.equals(id)) {
                return p;
            }
        }
        return null;
    }

    public Profile create(String name, String templateId, String versionId, String loader) {
        Profile p = new Profile();
        p.id = Settings.randomId();
        p.name = name;
        p.versionId = versionId == null ? "" : versionId;
        p.loader = loader == null ? "vanilla" : loader;
        p.createdAt = System.currentTimeMillis();
        Template t = template(templateId);
        if (t != null) {
            p.ramMb = t.ramMb();
            p.jvmArgs = t.jvmArgs();
        }
        p.ensureFolders();
        profiles.add(p);
        selectedId = p.id;
        save();
        return p;
    }

    public Profile clone(Profile source) {
        Profile copy = source.copy();
        copy.ensureFolders();
        try {
            io.lumen.launcher.core.Fs.copyTree(source.gameDir(), copy.gameDir());
        } catch (IOException e) {
            Logs.get().warn("Clone without files: {}", e.toString());
        }
        profiles.add(copy);
        selectedId = copy.id;
        save();
        return copy;
    }

    public void remove(Profile p, boolean deleteFiles) {
        profiles.remove(p);
        if (p.id.equals(selectedId) && !profiles.isEmpty()) {
            selectedId = profiles.get(0).id;
        }
        if (deleteFiles) {
            try {
                io.lumen.launcher.core.Fs.deleteTree(p.gameDir());
            } catch (IOException ignored) {
            }
        }
        save();
    }

    public void move(Profile p, int delta) {
        int index = profiles.indexOf(p);
        int target = index + delta;
        if (index < 0 || target < 0 || target >= profiles.size()) {
            return;
        }
        profiles.remove(index);
        profiles.add(target, p);
        save();
    }

    public List<Profile> sorted(String mode) {
        List<Profile> copy = new ArrayList<>(profiles);
        Comparator<Profile> cmp = switch (mode == null ? "lastPlayed" : mode) {
            case "name" -> Comparator.comparing(p -> p.name == null ? "" : p.name.toLowerCase());
            case "playtime" -> Comparator.comparingLong((Profile p) -> p.playtimeSeconds).reversed();
            case "created" -> Comparator.comparingLong((Profile p) -> p.createdAt).reversed();
            default -> Comparator.comparingLong((Profile p) -> p.lastPlayed).reversed();
        };
        copy.sort((a, b) -> Boolean.compare(b.pinned, a.pinned) != 0
                ? Boolean.compare(b.pinned, a.pinned) : cmp.compare(a, b));
        return copy;
    }

    public List<String> groups() {
        return profiles.stream().map(p -> p.group).filter(g -> g != null && !g.isBlank())
                .distinct().sorted().toList();
    }

    /** First run: create a playable default instance using whatever version we can see. */
    public Profile ensureDefault() {
        if (!profiles.isEmpty()) {
            return selected();
        }
        String version = VersionService.latestRelease();
        if (version.isEmpty() && !VersionService.localVersions().isEmpty()) {
            version = VersionService.localVersions().get(0);
        }
        return create("My World", "vanilla", version, "vanilla");
    }

    public record Template(String id, String name, String description, String loader, int ramMb, String jvmArgs) {
        @Override
        public String toString() {
            return name == null ? id : name;
        }
    }

    public static final List<Template> TEMPLATES = List.of(
            new Template("vanilla", "Vanilla", "Clean Minecraft, no mods.", "vanilla", 4096, ""),
            new Template("performance", "Performance", "Fabric with Sodium and Lithium.",
                    "fabric", 4096, "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=50"),
            new Template("modded", "Modded", "Fabric with more RAM and Aikar flags.",
                    "fabric", 6144, "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=50 "
                    + "-XX:+UnlockExperimentalVMOptions -XX:G1NewSizePercent=30 -XX:G1MaxNewSizePercent=40 "
                    + "-XX:G1HeapRegionSize=8M -XX:G1ReservePercent=20"),
            new Template("lowend", "Low-end PC", "2 GB RAM, small window, fast graphics.", "vanilla", 2048,
                    "-XX:+UseSerialGC -XX:TieredStopAtLevel=1"),
            new Template("pvp", "PvP", "Low render distance profile with smooth GC.", "vanilla", 3072,
                    "-XX:+UseG1GC -XX:MaxGCPauseMillis=30"),
            new Template("builder", "Builder", "More RAM for big builds and shaders.", "vanilla", 6144,
                    "-XX:+UseG1GC"));

    public static Template template(String id) {
        for (Template t : TEMPLATES) {
            if (t.id().equals(id)) {
                return t;
            }
        }
        return TEMPLATES.get(0);
    }
}
