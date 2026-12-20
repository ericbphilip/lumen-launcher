package io.lumen.launcher.ui;

import io.lumen.launcher.core.Logs;
import io.lumen.launcher.core.Settings;
import javafx.scene.Scene;
import javafx.scene.text.Font;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Swaps CSS themes, accent colour, UI scale and the bundled pixel font. */
public final class ThemeManager {
    private static final Map<String, String> THEMES = new LinkedHashMap<>();
    private static Scene scene;
    private static String theme = "dark";
    private static Path customThemeCss;
    private static final String PIXEL = "/fonts/PressStart2P-Regular.ttf";

    private ThemeManager() {
    }

    public static void init() {
        THEMES.put("dark", "/css/base.css");
        THEMES.put("light", "/css/light.css");
        THEMES.put("amoled", "/css/amoled.css");
        THEMES.put("glass", "/css/glass.css");
        THEMES.put("pixel", "/css/pixel.css");
        THEMES.put("contrast", "/css/contrast.css");
        loadFonts();
        theme = Settings.get().theme;
        watchWindows();
        io.lumen.launcher.plugins.PluginHost.loadAll();
        for (var e : io.lumen.launcher.plugins.PluginHost.THEMES.entrySet()) {
            THEMES.put(e.getKey(), e.getValue().toUri().toString());
        }
    }

    public static Map<String, String> themes() {
        return THEMES;
    }

    public static String currentTheme() {
        return theme;
    }

    public static void loadFonts() {
        try {
            var stream = ThemeManager.class.getResourceAsStream(PIXEL);
            if (stream != null) {
                Font.loadFont(stream, 10);
            }
        } catch (Exception e) {
            Logs.get().debug("Pixel font missing: {}", e.toString());
        }
        try {
            Path dir = io.lumen.launcher.core.Dirs.of("fonts");
            Files.createDirectories(dir);
            try (var list = Files.list(dir)) {
                list.filter(p -> p.getFileName().toString().toLowerCase().endsWith(".ttf"))
                        .forEach(p -> Font.loadFont(p.toUri().toString(), 12));
            }
        } catch (Exception ignored) {
        }
    }

    public static void attach(Scene s) {
        scene = s;
        apply(s, theme, Settings.get().accent);
    }

    /**
     * Style every window, including dialogs and popups. Without this, text areas in
     * dialogs keep the light default look and some labels become hard to read.
     */
    private static void watchWindows() {
        for (javafx.stage.Window w : javafx.stage.Window.getWindows()) {
            trackWindow(w);
        }
        javafx.stage.Window.getWindows().addListener(
                (javafx.collections.ListChangeListener<javafx.stage.Window>) change -> {
                    while (change.next()) {
                        for (javafx.stage.Window w : change.getAddedSubList()) {
                            trackWindow(w);
                        }
                    }
                });
    }

    private static void trackWindow(javafx.stage.Window w) {
        if (w.getScene() != null) {
            applyWindow(w);
            return;
        }
        w.sceneProperty().addListener((o, a, b) -> {
            if (b != null) {
                applyWindow(w);
            }
        });
    }

    private static void applyWindow(javafx.stage.Window w) {
        // One hook for every window: the launcher, dialogs, popups and tool windows.
        if (w instanceof javafx.stage.Stage stage) {
            AppIcon.apply(stage);
        }
        Scene s = w.getScene();
        if (s == null || s.getStylesheets().contains(css("base"))) {
            return;
        }
        if (scene == null) {
            // The first window is the launcher itself; reload() should restyle it.
            apply(s, theme, Settings.get().accent);
        } else {
            apply(s, theme, Settings.get().accent, false);
        }
    }

    public static void apply(Scene s, String name, String accent) {
        apply(s, name, accent, true);
    }

    public static void apply(Scene s, String name, String accent, boolean track) {
        if (s == null) {
            return;
        }
        if (track) {
            scene = s;
        }
        theme = name;
        s.getStylesheets().setAll(css("base"));
        String css = THEMES.getOrDefault(name, "/css/base.css");
        if (css.startsWith("file:") || css.startsWith("jar:")) {
            s.getStylesheets().add(css);
        } else if (ThemeManager.class.getResource(css) != null) {
            s.getStylesheets().add(ThemeManager.class.getResource(css).toExternalForm());
        }
        double scale = Settings.get().uiScale;
        String style = "-accent: " + accent + "; -fx-font-size: " + Math.round(13 * scale) + "px;";
        if ("pixel".equals(name)) {
            style += " -fx-font-family: 'Press Start 2P';";
        } else {
            style += " -fx-font-family: 'Segoe UI', 'Inter', sans-serif;";
        }
        if (!s.getRoot().getStyleClass().contains("root")) {
            s.getRoot().getStyleClass().add("root");
        }
        s.getRoot().setStyle(style);
        if (Settings.get().compactLayout) {
            if (!s.getRoot().getStyleClass().contains("compact")) {
                s.getRoot().getStyleClass().add("compact");
            }
        } else {
            s.getRoot().getStyleClass().remove("compact");
        }
        setCornerRadius(s, Settings.get().cornerRadius);
    }

    private static String css(String name) {
        var url = ThemeManager.class.getResource("/css/" + name + ".css");
        return url == null ? "" : url.toExternalForm();
    }

    public static void setCornerRadius(Scene s, int radius) {
        s.getRoot().setStyle(s.getRoot().getStyle() + " -fx-background-radius: " + Math.max(0, radius) + "px;");
    }

    public static void reload() {
        if (scene != null) {
            apply(scene, Settings.get().theme, Settings.get().accent);
        }
    }
}
