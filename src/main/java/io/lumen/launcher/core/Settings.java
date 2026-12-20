package io.lumen.launcher.core;

import com.google.gson.Gson;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/** Persisted launcher settings. Atomic write, automatic backup of the last good copy. */
public class Settings {
    // Appearance
    public String theme = "dark";
    public String heroBanner = "dusk"; // dusk | night | sunrise | ocean | forest | amethyst | snow
    public static final String DEFAULT_ACCENT = "#E5A23C";
    public String accent = DEFAULT_ACCENT;
    public double uiScale = 1.0;
    public boolean animations = true;
    public int cornerRadius = 14;
    public boolean compactLayout = false;
    public String language = "en";
    public boolean autoThemeByTime = false;
    public String windowTitle = "Lumen Launcher";
    public String splashTip = "";
    public boolean showSplash = true;
    public double windowWidth = 1280;
    public double windowHeight = 820;
    public boolean maximized = false;

    // Background
    public String backgroundPath = "";
    public double backgroundDim = 0.55;
    public double backgroundBlur = 0;
    public String slideshowFolder = "";
    public int slideshowSeconds = 30;
    public boolean useProfileBackground = true;

    // Music and sound
    public int weeklyGoalHours = 5; // 0 = no weekly playtime goal
    public boolean musicEnabled = true;
    public String musicStart = ""; // auto | manual | off; empty = use musicEnabled
    public double musicVolume = 0.45;
    public boolean musicShuffle = false;
    public String musicRepeat = "all";
    public String musicFolder = "";
    public List<String> playlist = new ArrayList<>();
    public boolean soundsEnabled = true;
    public boolean fadeMusicOnLaunch = true;

    // Behaviour
    public String closeBehaviour = "keep"; // keep | close | minimize
    public boolean minimizeOnLaunch = true;
    public boolean autoUpdate = true;
    public boolean checkUpdatesOnStart = true;
    public String updateChannel = "stable";
    public boolean discordEnabled = false;
    public boolean trayEnabled = true;
    public boolean backupWorldsBeforeLaunch = false;
    public int backupKeep = 10;
    public boolean verifyFilesBeforeLaunch = false;
    public boolean microsoftLoginEnabled = false;

    // Accounts / profiles
    public String lastProfileId = "";
    public String lastAccountId = "";

    // Downloads and Java
    public int downloadThreads = 12;
    public String javaPathOverride = "";
    public int defaultRamMb = 4096;
    public List<String> favoriteVersions = new ArrayList<>();

    // Integrations (placeholders, set by the user)
    public String microsoftClientId = ""; // Azure app client id, empty = Microsoft login disabled
    public String curseForgeApiKey = "";  // CurseForge API key, empty = CurseForge disabled
    public String updateManifestUrl = ""; // Optional JSON with {version, notes, url}
    public String discordClientId = "";   // Discord application id, empty = RPC disabled

    // Player-friendly names for installed versions (id -> shown name).
    public java.util.LinkedHashMap<String, String> versionNames = new java.util.LinkedHashMap<>();

    // First run / admin
    public boolean firstRun = true;
    public String adminPasswordHash = ""; // sha-256, empty = default password "lumen-dev"
    public boolean devMode = false;

    // Transient
    public transient String lastError = "";

    private static Settings instance;

    public static synchronized Settings get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    public static synchronized void set(Settings s) {
        instance = s;
    }

    private static Settings load() {
        Path file = Dirs.settings();
        try {
            if (Files.exists(file)) {
                Settings s = Json.read(file, Settings.class);
                if (s != null) {
                    s.normalise();
                    return s;
                }
            }
        } catch (Exception e) {
            Logs.get().warn("Settings unreadable, using defaults: {}", e.toString());
            try {
                if (Files.exists(file)) {
                    Files.copy(file, file.resolveSibling("settings.corrupt.json"),
                            StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException ignored) {
            }
        }
        return new Settings();
    }

    public void normalise() {
        if (playlist == null) {
            playlist = new ArrayList<>();
        }
        if (favoriteVersions == null) {
            favoriteVersions = new ArrayList<>();
        }
        if (uiScale < 0.6 || uiScale > 2.2) {
            uiScale = 1.0;
        }
        if (downloadThreads < 1 || downloadThreads > 64) {
            downloadThreads = 12;
        }
        if (defaultRamMb < 512) {
            defaultRamMb = 4096;
        }
        if (weeklyGoalHours < 0 || weeklyGoalHours > 168) {
            weeklyGoalHours = 5;
        }
        if (theme == null) {
            theme = "dark";
        }
        if (heroBanner == null || heroBanner.isBlank()) {
            heroBanner = "dusk";
        }
        // Old default accents (violet, green) become the new default (gold).
        if (accent == null || accent.isBlank() || "#8B7CFF".equalsIgnoreCase(accent)
                || "#5C9C4D".equalsIgnoreCase(accent)) {
            accent = DEFAULT_ACCENT;
        }
        if (musicRepeat == null) {
            musicRepeat = "all";
        }
    }

    public synchronized void save() {
        try {
            Path file = Dirs.settings();
            if (Files.exists(file)) {
                Files.copy(file, file.resolveSibling("settings.bak.json"), StandardCopyOption.REPLACE_EXISTING);
            }
            Json.write(file, this);
        } catch (Exception e) {
            Logs.get().error("Cannot save settings", e);
        }
    }

    public void setAdminPassword(String plain) {
        adminPasswordHash = sha256(plain == null ? "" : plain);
        save();
    }

    public boolean checkAdminPassword(String plain) {
        if (adminPasswordHash == null || adminPasswordHash.isBlank()) {
            return "lumen-dev".equals(plain);
        }
        return adminPasswordHash.equals(sha256(plain == null ? "" : plain));
    }

    public static String sha256(String text) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            return java.util.HexFormat.of().formatHex(md.digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return "";
        }
    }

    public static String randomId() {
        return java.util.UUID.randomUUID().toString().substring(0, 8);
    }
}
