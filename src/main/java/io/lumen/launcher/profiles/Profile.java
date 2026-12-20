package io.lumen.launcher.profiles;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Fs;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A launcher instance: its own version, settings and game folder. */
public class Profile {
    public String id;
    public String name;
    public String versionId = "";
    public String loader = "vanilla";
    public String iconPath = "";
    public String bannerPath = "";
    public String backgroundPath = "";
    public String group = "";
    public List<String> tags = new ArrayList<>();

    public int ramMb = 4096;
    public String jvmArgs = "";
    public String javaPath = "";
    public int width = 1280;
    public int height = 720;
    public boolean fullscreen = false;
    public boolean pinned = false;
    public boolean favorite = false;

    public Map<String, String> env = new LinkedHashMap<>();
    public String preLaunch = "";
    public String postExit = "";
    public String notes = "";
    public String musicFolder = "";
    public boolean autoBackupWorlds = false;

    public long playtimeSeconds = 0;
    public long lastPlayed = 0;
    public long createdAt = System.currentTimeMillis();

    public Profile() {
    }

    public Path gameDir() {
        return Dirs.profilesDir().resolve(id);
    }

    public Path modsDir() {
        return gameDir().resolve("mods");
    }

    public Path resourcePacksDir() {
        return gameDir().resolve("resourcepacks");
    }

    public Path shaderPacksDir() {
        return gameDir().resolve("shaderpacks");
    }

    public Path savesDir() {
        return gameDir().resolve("saves");
    }

    public Path screenshotsDir() {
        return gameDir().resolve("screenshots");
    }

    public void ensureFolders() {
        for (Path p : List.of(gameDir(), modsDir(), resourcePacksDir(), shaderPacksDir(), savesDir(),
                screenshotsDir(), gameDir().resolve("logs"), gameDir().resolve("config"),
                gameDir().resolve("datapacks"))) {
            try {
                Files.createDirectories(p);
            } catch (Exception ignored) {
            }
        }
    }

    public void recordPlaytime(long seconds) {
        playtimeSeconds += Math.max(0, seconds);
        lastPlayed = System.currentTimeMillis();
    }

    public String playtimeLabel() {
        return Fs.humanPlaytime(playtimeSeconds);
    }

    @Override
    public String toString() {
        return name == null || name.isBlank() ? id : name;
    }

    public Profile copy() {
        Profile p = new Profile();
        p.id = io.lumen.launcher.core.Settings.randomId();
        p.name = name + " copy";
        p.versionId = versionId;
        p.loader = loader;
        p.iconPath = iconPath;
        p.bannerPath = bannerPath;
        p.backgroundPath = backgroundPath;
        p.group = group;
        p.tags = new ArrayList<>(tags);
        p.ramMb = ramMb;
        p.jvmArgs = jvmArgs;
        p.javaPath = javaPath;
        p.width = width;
        p.height = height;
        p.fullscreen = fullscreen;
        p.env = new LinkedHashMap<>(env);
        p.preLaunch = preLaunch;
        p.postExit = postExit;
        p.notes = notes;
        p.musicFolder = musicFolder;
        p.autoBackupWorlds = autoBackupWorlds;
        p.createdAt = System.currentTimeMillis();
        return p;
    }
}
