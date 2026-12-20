package io.lumen.launcher.ui;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.I18n;
import io.lumen.launcher.core.Settings;
import io.lumen.launcher.java.JavaManager;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.nio.file.Path;
import java.util.List;

/** Every launcher setting in one scrollable page. */
public class SettingsPage extends VBox implements Refreshable {
    private final MainView app;
    private final VBox content = new VBox(14);
    private final Label status = Ui.label("", "muted", "small");
    private int versionClicks;
    private long lastVersionClick;

    public SettingsPage(MainView app) {
        super(10);
        this.app = app;
        Scroll: {
            getChildren().add(Ui.scroll(content));
        }
        VBox.setVgrow(getChildren().get(0), Priority.ALWAYS);
        refresh();
    }

    @Override
    public void refresh() {
        content.getChildren().clear();
        Settings s = Settings.get();

        ComboBox<String> theme = options(themeOptions(), s.theme);
        ColorPicker accent = new ColorPicker(Color.web(s.accent));
        Slider scale = slider(0.7, 1.8, s.uiScale);
        Slider corners = slider(0, 28, s.cornerRadius);
        CheckBox animations = new CheckBox("Animations");
        animations.setSelected(s.animations);
        CheckBox compact = new CheckBox("Compact layout");
        compact.setSelected(s.compactLayout);
        ComboBox<String> language = options(new String[][]{
                {"en", "English"}, {"de", "German"}, {"fr", "French"},
                {"es", "Spanish"}, {"pt-BR", "Portuguese (Brazil)"}}, s.language);

        content.getChildren().add(section("APPEARANCE",
                field("Theme", theme),
                field("Accent", accent),
                sliderRow("UI scale", scale, v -> Math.round(v * 100) + " %"),
                sliderRow("Corner radius", corners, v -> Math.round(v) + " px"),
                row(animations, compact),
                field("Language", language)));

        TextField background = new TextField(s.backgroundPath == null ? "" : s.backgroundPath);
        background.setEditable(false);
        Button choose = Ui.button("Choose image", FontAwesomeSolid.IMAGE, () -> {
            Path path = Ui.fileChooserOpen(app.stage(), "Background image",
                    ".png", ".jpg", ".jpeg", ".gif", ".mp4", ".webm");
            if (path != null) {
                background.setText(path.toString());
            }
        });
        Button clear = Ui.button("Clear", FontAwesomeSolid.TIMES, () -> background.setText(""));
        Slider dim = slider(0, 0.95, s.backgroundDim);
        Slider blur = slider(0, 30, s.backgroundBlur);
        CheckBox profileBackground = new CheckBox("Use the profile background when it has one");
        profileBackground.setSelected(s.useProfileBackground);
        TextField slideshow = new TextField(s.slideshowFolder == null ? "" : s.slideshowFolder);
        slideshow.setEditable(false);
        Button slideshowChoose = Ui.button("Slideshow folder", FontAwesomeSolid.FOLDER_OPEN,
                () -> folderInto(slideshow));

        content.getChildren().add(section("BACKGROUND",
                row(background, choose, clear),
                sliderRow("Dim", dim, v -> Math.round(v * 100) + " %"),
                sliderRow("Blur", blur, v -> Math.round(v) + " px"),
                profileBackground,
                row(slideshow, slideshowChoose)));

        Label trackCount = Ui.label(trackCountText(), "muted", "small");
        Button addMusic = Ui.button("Add music files", FontAwesomeSolid.PLUS, () -> {
            List<Path> files = Ui.filesChooserOpen(app.stage(), "Add music",
                    ".mp3", ".wav", ".m4a", ".aac", ".ogg", ".flac", ".mp4");
            for (Path file : files) {
                MusicPlayer.get().add(file);
            }
            if (!files.isEmpty()) {
                Ui.toast(files.size() + " song" + (files.size() == 1 ? "" : "s") + " added.");
            }
            trackCount.setText(trackCountText());
        });
        Button addMusicFolder = Ui.button("Add music folder", FontAwesomeSolid.FOLDER_OPEN, () -> {
            Path folder = Ui.folderChooserOpen(app.stage(), "Choose a music folder");
            if (folder == null) {
                return;
            }
            s.musicFolder = folder.toString();
            s.save();
            MusicPlayer.get().add(folder);
            trackCount.setText(trackCountText());
            Ui.toast("Music folder added.");
        });
        ComboBox<String> musicStart = options(MUSIC_START_OPTIONS, MusicPlayer.startMode(s));
        Slider volume = slider(0, 1, s.musicVolume);
        CheckBox shuffle = new CheckBox("Shuffle");
        shuffle.setSelected(s.musicShuffle);
        ComboBox<String> repeat = options(REPEAT_OPTIONS, s.musicRepeat);
        content.getChildren().add(section("MUSIC",
                field("When the launcher opens", musicStart),
                row(addMusic, addMusicFolder, trackCount),
                sliderRow("Volume", volume, v -> Math.round(v * 100) + " %"), row(shuffle, repeat),
                Ui.label("Add your own songs here or on the Music page. They play in the launcher only.",
                        "muted", "small"),
                Ui.label("MP3, WAV and M4A play directly. OGG needs ffmpeg.exe in the tools folder.",
                        "muted", "small")));

        Spinner<Integer> threads = new Spinner<>();
        threads.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 64, s.downloadThreads));
        Spinner<Integer> ram = new Spinner<>();
        ram.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(512, 32768,
                s.defaultRamMb, 512));
        CheckBox verify = new CheckBox("Verify game files before launch");
        verify.setSelected(s.verifyFilesBeforeLaunch);
        content.getChildren().add(section("DOWNLOADS",
                field("Parallel downloads", threads),
                field("Default memory (MB)", ram),
                verify));

        VBox javaList = new VBox(4);
        List<JavaManager.JavaInstall> installs = JavaManager.installed();
        if (installs.isEmpty()) {
            javaList.getChildren().add(Ui.label("No Java found yet. The launcher downloads Java when needed.",
                    "muted", "small"));
        }
        for (JavaManager.JavaInstall install : installs) {
            javaList.getChildren().add(Ui.label("• " + install.label(), "small"));
        }
        TextField javaPath = new TextField(s.javaPathOverride == null ? "" : s.javaPathOverride);
        javaPath.setPromptText("Path to java.exe (optional)");
        Button testJava = Ui.button("Test", FontAwesomeSolid.CHECK, () -> {
            String path = javaPath.getText() == null ? "" : javaPath.getText().trim();
            if (path.isBlank()) {
                Ui.error("No path", "Write the full path to java.exe first.");
                return;
            }
            String result = JavaManager.test(Path.of(path));
            status.setText(result);
            Ui.toast(result);
        });
        content.getChildren().add(section("JAVA", javaList, row(javaPath, testJava)));

        ComboBox<String> close = options(CLOSE_OPTIONS, s.closeBehaviour);
        CheckBox tray = new CheckBox("Tray icon");
        tray.setSelected(s.trayEnabled);
        CheckBox autoUpdate = new CheckBox("Check for launcher updates");
        autoUpdate.setSelected(s.checkUpdatesOnStart);
        CheckBox backup = new CheckBox("Back up worlds before launch");
        backup.setSelected(s.backupWorldsBeforeLaunch);
        CheckBox minimizeOnLaunch = new CheckBox("Minimize the launcher when the game starts");
        minimizeOnLaunch.setSelected(s.minimizeOnLaunch);
        content.getChildren().add(section("BEHAVIOUR",
                field("When I close the window", close),
                row(tray, autoUpdate, backup),
                minimizeOnLaunch));

        TextField microsoftId = new TextField(value(s.microsoftClientId));
        microsoftId.setPromptText("Azure application CLIENT_ID (empty = off)");
        TextField curseKey = new TextField(value(s.curseForgeApiKey));
        curseKey.setPromptText("CurseForge API key (empty = off)");
        TextField discordId = new TextField(value(s.discordClientId));
        discordId.setPromptText("Discord application ID (empty = off)");
        CheckBox discord = new CheckBox("Discord rich presence");
        discord.setSelected(s.discordEnabled);
        TextField updateUrl = new TextField(value(s.updateManifestUrl));
        updateUrl.setPromptText("Update manifest URL (empty = off)");
        content.getChildren().add(section("INTEGRATIONS",
                field("Microsoft client ID", microsoftId),
                field("CurseForge API key", curseKey),
                row(discordId, discord),
                field("Update manifest URL", updateUrl),
                Ui.label("These are optional. Offline accounts need none of them.", "muted", "small")));

        Label version = Ui.label("Lumen Launcher " + io.lumen.launcher.Main.version(), "muted", "small");
        version.setOnMouseClicked(e -> {
            long now = System.currentTimeMillis();
            versionClicks = now - lastVersionClick < 1500 ? versionClicks + 1 : 1;
            lastVersionClick = now;
            if (versionClicks >= 5) {
                versionClicks = 0;
                AdminPanel.show(app);
            }
        });
        content.getChildren().add(section("ABOUT",
                version,
                Ui.label("Data folder: " + Dirs.root(), "muted", "small"),
                row(Ui.button("Open data folder", FontAwesomeSolid.FOLDER_OPEN, () -> Ui.open(Dirs.root())),
                        Ui.button("Open logs", FontAwesomeSolid.FILE_ALT, () -> Ui.open(Dirs.logs())),
                        Ui.button("Diagnostics", FontAwesomeSolid.STETHOSCOPE, () ->
                                Ui.toast(JavaManager.diagnostics().replace('\n', ' ')))),
                Ui.label("Hidden panel: click the version text above 5 times. The default password is lumen-dev.",
                        "tiny")));

        Button save = Ui.button("Save settings", FontAwesomeSolid.SAVE, () -> {
            s.theme = valueOf(theme, themeOptions(), "dark");
            s.accent = hex(accent.getValue());
            s.uiScale = scale.getValue();
            s.cornerRadius = (int) Math.round(corners.getValue());
            s.animations = animations.isSelected();
            s.compactLayout = compact.isSelected();
            s.language = valueOf(language, LANGUAGE_OPTIONS, "en");
            s.backgroundPath = background.getText();
            s.backgroundDim = dim.getValue();
            s.backgroundBlur = blur.getValue();
            s.useProfileBackground = profileBackground.isSelected();
            s.slideshowFolder = slideshow.getText();
            s.musicStart = valueOf(musicStart, MUSIC_START_OPTIONS, "auto");
            s.musicEnabled = !"off".equals(s.musicStart);
            s.musicVolume = volume.getValue();
            s.musicShuffle = shuffle.isSelected();
            s.musicRepeat = valueOf(repeat, REPEAT_OPTIONS, "all");
            s.downloadThreads = threads.getValue();
            s.defaultRamMb = ram.getValue();
            s.verifyFilesBeforeLaunch = verify.isSelected();
            s.javaPathOverride = javaPath.getText() == null ? "" : javaPath.getText().trim();
            s.closeBehaviour = valueOf(close, CLOSE_OPTIONS, "keep");
            s.trayEnabled = tray.isSelected();
            s.checkUpdatesOnStart = autoUpdate.isSelected();
            s.backupWorldsBeforeLaunch = backup.isSelected();
            s.minimizeOnLaunch = minimizeOnLaunch.isSelected();
            s.microsoftClientId = microsoftId.getText() == null ? "" : microsoftId.getText().trim();
            s.curseForgeApiKey = curseKey.getText() == null ? "" : curseKey.getText().trim();
            s.discordClientId = discordId.getText() == null ? "" : discordId.getText().trim();
            s.discordEnabled = discord.isSelected();
            s.updateManifestUrl = updateUrl.getText() == null ? "" : updateUrl.getText().trim();
            I18n.setLocale(s.language);
            s.save();
            ThemeManager.apply(app.stage().getScene(), s.theme, s.accent);
            app.applyBackground();
            MusicPlayer.get().applySettings();
            MusicPlayer.get().applyStartMode();
            app.toast("Settings saved.");
        });
        save.getStyleClass().add("primary");
        HBox footer = Ui.row(10, save, status, Ui.spacer(),
                Ui.button("Reset appearance", FontAwesomeSolid.UNDO, () -> {
                    s.theme = "dark";
                    s.accent = Settings.DEFAULT_ACCENT;
                    s.uiScale = 1.0;
                    s.cornerRadius = 8;
                    s.save();
                    ThemeManager.reload();
                    refresh();
                }));
        footer.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll();
        content.getChildren().add(footer);
    }

    private static final String[][] CLOSE_OPTIONS = {
            {"keep", "Keep running in the tray"},
            {"minimize", "Minimize to the taskbar"},
            {"close", "Close the launcher"}};
    private static final String[][] REPEAT_OPTIONS = {
            {"all", "Repeat the whole list"},
            {"one", "Repeat one song"},
            {"none", "No repeat"}};
    private static final String[][] MUSIC_START_OPTIONS = {
            {"auto", "Play when the launcher opens"},
            {"manual", "Start paused (I press Play)"},
            {"off", "Do not play"}};
    private static final String[][] LANGUAGE_OPTIONS = {
            {"en", "English"}, {"de", "German"}, {"fr", "French"},
            {"es", "Spanish"}, {"pt-BR", "Portuguese (Brazil)"}};

    /** A drop-down that shows plain words but saves the short value next to each label. */
    private static ComboBox<String> options(String[][] pairs, String selected) {
        ComboBox<String> box = new ComboBox<>();
        for (String[] pair : pairs) {
            box.getItems().add(pair[1]);
        }
        for (int i = 0; i < pairs.length; i++) {
            if (pairs[i][0].equals(selected)) {
                box.getSelectionModel().select(i);
                return box;
            }
        }
        box.getSelectionModel().select(0);
        return box;
    }

    private static String valueOf(ComboBox<String> box, String[][] pairs, String fallback) {
        int i = box.getSelectionModel().getSelectedIndex();
        return i < 0 || i >= pairs.length ? fallback : pairs[i][0];
    }

    private static String[][] themeOptions() {
        List<String> keys = List.copyOf(ThemeManager.themes().keySet());
        String[][] pairs = new String[keys.size()][2];
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            pairs[i] = new String[]{key, key.isEmpty() ? key
                    : Character.toUpperCase(key.charAt(0)) + key.substring(1)};
        }
        return pairs;
    }

    private static String trackCountText() {
        int n = MusicPlayer.get().playlist().size();
        return n == 0 ? "No songs added yet" : n + " song" + (n == 1 ? "" : "s") + " in your playlist";
    }

    private static String value(String text) {
        return text == null ? "" : text;
    }

    private VBox section(String title, javafx.scene.Node... nodes) {
        VBox box = Ui.card(Ui.label(title, "section-title"));
        box.getChildren().addAll(nodes);
        return box;
    }

    private static HBox field(String name, javafx.scene.Node control) {
        Label label = Ui.label(name, "settings-label");
        label.setMinWidth(190);
        if (control instanceof javafx.scene.layout.Region region) {
            region.setMaxWidth(Double.MAX_VALUE);
        }
        HBox row = new HBox(12, label, control);
        row.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(control, Priority.ALWAYS);
        return row;
    }

    private static HBox row(javafx.scene.Node... nodes) {
        HBox row = new HBox(12, nodes);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static HBox sliderRow(String name, Slider slider, java.util.function.Function<Double, String> format) {
        Label label = Ui.label(name, "settings-label");
        label.setMinWidth(190);
        Label value = Ui.label(format.apply(slider.getValue()), "muted", "small");
        value.setMinWidth(56);
        slider.valueProperty().addListener((o, a, b) -> value.setText(format.apply(b.doubleValue())));
        HBox row = new HBox(12, label, slider, value);
        row.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(slider, Priority.ALWAYS);
        return row;
    }

    private static Slider slider(double min, double max, double value) {
        Slider slider = new Slider(min, max, value);
        slider.setPrefWidth(260);
        return slider;
    }

    private void folderInto(TextField field) {
        Path folder = Ui.folderChooserOpen(app.stage(), "Choose a folder");
        if (folder != null) {
            field.setText(folder.toString());
        }
    }

    private static String hex(Color color) {
        return String.format("#%02X%02X%02X", (int) Math.round(color.getRed() * 255),
                (int) Math.round(color.getGreen() * 255), (int) Math.round(color.getBlue() * 255));
    }

    private static PasswordField hidden() {
        return new PasswordField();
    }
}
