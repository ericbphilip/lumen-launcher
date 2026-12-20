package io.lumen.launcher.ui;

import io.lumen.launcher.auth.AccountStore;
import io.lumen.launcher.content.Servers;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.core.Net;
import io.lumen.launcher.core.Settings;
import io.lumen.launcher.download.Progress;
import io.lumen.launcher.download.VersionFiles;
import io.lumen.launcher.java.JavaManager;
import io.lumen.launcher.launch.CrashAnalyzer;
import io.lumen.launcher.launch.LaunchService;
import io.lumen.launcher.launch.PlaytimeStore;
import io.lumen.launcher.model.Account;
import io.lumen.launcher.model.VersionJson;
import io.lumen.launcher.profiles.Profile;
import io.lumen.launcher.profiles.ProfileStore;
import io.lumen.launcher.social.DiscordRpc;
import io.lumen.launcher.versions.VersionService;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Slider;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** The launcher window: title bar, sidebar, background, pages, launch flow. */
public class MainView extends StackPane {
    private final Stage stage;
    private final BackgroundView background = new BackgroundView();
    private final BorderPane shell = new BorderPane();
    private final StackPane pageHost = new StackPane();
    private final Map<String, Node> pages = new LinkedHashMap<>();
    private final Map<String, Button> navButtons = new LinkedHashMap<>();
    private final Label pageTitle = Ui.label("Home", "title");
    private final Label offlineBadge = Ui.label("OFFLINE", "badge-offline");
    private final Label accountChip = Ui.label("Player", "chip");
    private final Label musicLabel = Ui.label("No music", "muted", "small");
    private final Canvas spectrumCanvas = new Canvas(190, 26);
    private final VBox progressBox = new VBox(8);
    private final StackPane overlay = new StackPane();
    private final Canvas particleCanvas = new Canvas();
    private GameLogView logView;
    private String activePage = "home";
    private double dragX;
    private double dragY;
    private long frame;

    public MainView(Stage stage) {
        this.stage = stage;
        getStyleClass().add("root");
        build();
        setupScene();
        buildMusicBar();
        showPage("home");
        startOverlayAnimation();
        Net.addStatusListener(online -> Platform.runLater(this::updateNetworkBadge));
        updateNetworkBadge();
        refreshAccountChip();
        applyBackground();
    }

    private void build() {
        background.setMouseTransparent(true);
        shell.setPickOnBounds(false);
        shell.getStyleClass().add("shell");
        getChildren().addAll(background, shell, overlay);
        overlay.setPickOnBounds(false);
        overlay.setAlignment(Pos.BOTTOM_CENTER);
        overlay.setPadding(new Insets(0, 0, 70, 0));
        // Fill the window, so the progress card and toasts align at the bottom centre.
        overlay.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        particleCanvas.widthProperty().bind(widthProperty());
        particleCanvas.heightProperty().bind(heightProperty());
        particleCanvas.setMouseTransparent(true);

        HBox titleBar = buildTitleBar();
        shell.setTop(titleBar);
        shell.setLeft(buildSidebar());
        shell.setCenter(buildContent());
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        clip.setArcWidth(Settings.get().cornerRadius * 2);
        clip.setArcHeight(Settings.get().cornerRadius * 2);
        setClip(clip);
    }

    private HBox buildTitleBar() {
        HBox bar = new HBox(10);
        bar.getStyleClass().add("title-bar");
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 8, 8, 14));
        Label logo = Ui.label("LUMEN", "logo");
        javafx.scene.image.ImageView brand = AppIcon.view(22);
        brand.setSmooth(true);
        Label version = Ui.label("v" + io.lumen.launcher.Main.version(), "muted", "small");
        offlineBadge.setVisible(false);
        offlineBadge.setManaged(false);
        accountChip.setOnMouseClicked(e -> showPage("accounts"));
        accountChip.setTooltip(new Tooltip("Switch account"));
        Button palette = Ui.iconButton(FontAwesomeSolid.SEARCH, "Command palette (Ctrl+K)",
                this::openPalette);
        Button min = windowButton(FontAwesomeSolid.MINUS, "Minimize", () -> stage.setIconified(true));
        Button max = windowButton(FontAwesomeSolid.SQUARE, "Maximize", toggleMaximise);
        Button close = windowButton(FontAwesomeSolid.TIMES, "Close", this::requestClose);
        close.getStyleClass().add("close-button");
        Region drag = new Region();
        HBox.setHgrow(drag, Priority.ALWAYS);
        drag.setOnMousePressed(e -> {
            dragX = e.getSceneX();
            dragY = e.getSceneY();
        });
        drag.setOnMouseDragged(e -> {
            if (!stage.isMaximized()) {
                stage.setX(e.getScreenX() - dragX);
                stage.setY(e.getScreenY() - dragY);
            }
        });
        drag.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                toggleMaximise.run();
            }
        });
        bar.getChildren().addAll(brand, logo, version, Ui.spacer(), offlineBadge, accountChip, palette,
                min, max, close);
        return bar;
    }

    private Button windowButton(FontAwesomeSolid icon, String tip, Runnable action) {
        Button b = Ui.iconButton(icon, tip, action);
        b.getStyleClass().add("window-button");
        b.setFocusTraversable(false);
        return b;
    }

    private final Runnable toggleMaximise = this::toggleMaximiseNow;

    private void toggleMaximiseNow() {
        stage.setMaximized(!stage.isMaximized());
    }

    private VBox buildSidebar() {
        VBox side = new VBox(4);
        side.getStyleClass().add("sidebar");
        side.setPadding(new Insets(12, 10, 12, 10));
        side.setPrefWidth(214);
        side.setMinWidth(200);
        side.setMaxWidth(230);

        addNav(side, "home", "Home", FontAwesomeSolid.HOME, () -> new HomePage(this));
        addNav(side, "profiles", "Profiles", FontAwesomeSolid.GAMEPAD, () -> new ProfilesPage(this));
        addNav(side, "versions", "Versions", FontAwesomeSolid.CUBES, () -> new VersionsPage(this));
        addNav(side, "mods", "Mods", FontAwesomeSolid.PUZZLE_PIECE, () -> new ModsPage(this));
        addNav(side, "worlds", "Worlds", FontAwesomeSolid.GLOBE, () -> new WorldsPage(this));
        addNav(side, "screenshots", "Screenshots", FontAwesomeSolid.IMAGE, () -> new ScreenshotsPage(this));
        addNav(side, "servers", "Servers", FontAwesomeSolid.SERVER, () -> new ServersPage(this));
        addNav(side, "music", "Music", FontAwesomeSolid.MUSIC, () -> new MusicPage(this));
        addNav(side, "accounts", "Accounts", FontAwesomeSolid.USER, () -> new AccountsPage(this));
        addNav(side, "stats", "Stats", FontAwesomeSolid.CHART_BAR, () -> new StatsPage(this));
        addNav(side, "settings", "Settings", FontAwesomeSolid.COG, () -> new SettingsPage(this));
        for (var plugin : io.lumen.launcher.plugins.PluginHost.PAGES.entrySet()) {
            addNav(side, "plugin:" + plugin.getKey(), plugin.getKey(), FontAwesomeSolid.PLUG,
                    plugin.getValue()::get);
        }

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        VBox musicBar = new VBox(6);
        musicBar.setPadding(new Insets(8, 2, 2, 2));
        Label title = Ui.label("Now playing", "muted", "section-head");
        musicLabel.setMaxWidth(180);
        HBox controls = new HBox(4);
        Button prev = Ui.iconButton(FontAwesomeSolid.STEP_BACKWARD, "Previous", () -> {
            MusicPlayer.get().previous();
            updateMusicLabel();
        });
        Button play = Ui.iconButton(FontAwesomeSolid.PLAY, "Play / pause", () -> {
            MusicPlayer.get().toggle();
            updateMusicLabel();
        });
        Button next = Ui.iconButton(FontAwesomeSolid.STEP_FORWARD, "Next", () -> {
            MusicPlayer.get().next();
            updateMusicLabel();
        });
        for (Button b : List.of(prev, play, next)) {
            b.setPadding(new Insets(4, 7, 4, 7));
        }
        Slider volume = new Slider(0, 1, MusicPlayer.get().volume());
        volume.setPrefWidth(180);
        volume.valueProperty().addListener((obs, o, n) -> MusicPlayer.get().setVolume(n.doubleValue()));
        controls.getChildren().addAll(prev, play, next, Ui.spacer(), spectrumCanvas);
        musicLabel.setOnMouseClicked(e -> showPage("music"));
        musicBar.getChildren().addAll(title, musicLabel, controls, volume);
        side.getChildren().addAll(spacer, musicBar);
        MusicPlayer.get().setTrackListener(name -> Platform.runLater(this::updateMusicLabel));
        return side;
    }

    private void addNav(VBox side, String id, String label, FontAwesomeSolid icon, Supplier<Node> factory) {
        Button b = new Button(label, Ui.icon(icon, 14));
        b.getStyleClass().add("nav-button");
        b.setMaxWidth(Double.MAX_VALUE);
        b.setAlignment(Pos.CENTER_LEFT);
        b.setGraphicTextGap(10);
        b.setOnAction(e -> showPage(id, factory));
        navButtons.put(id, b);
        side.getChildren().add(b);
    }

    private VBox buildContent() {
        VBox content = new VBox(12);
        content.setPadding(new Insets(16, 22, 22, 22));
        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getChildren().addAll(pageTitle, Ui.spacer());
        VBox.setVgrow(pageHost, Priority.ALWAYS);
        pageHost.setAlignment(Pos.TOP_LEFT);
        content.getChildren().addAll(header, pageHost);
        return content;
    }

    private void setupScene() {
        Scene scene = new Scene(this, 1120, 720);
        ThemeManager.attach(scene);
        stage.initStyle(StageStyle.UNDECORATED);
        stage.setScene(scene);
        stage.setTitle(Settings.get().windowTitle);
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        // Never open larger than the screen, even if an older size is saved.
        javafx.geometry.Rectangle2D screen = javafx.stage.Screen.getPrimary().getVisualBounds();
        double maxW = Math.max(900, screen.getWidth() * 0.9);
        double maxH = Math.max(600, screen.getHeight() * 0.9);
        double w = Settings.get().windowWidth > 900 ? Math.min(Settings.get().windowWidth, maxW) : 1120;
        double h = Settings.get().windowHeight > 600 ? Math.min(Settings.get().windowHeight, maxH) : 720;
        stage.setWidth(w);
        stage.setHeight(h);
        if (Settings.get().maximized) {
            stage.setMaximized(true);
        }
        stage.widthProperty().addListener((o, a, b) -> {
            if (!stage.isMaximized()) {
                Settings.get().windowWidth = b.doubleValue();
            }
        });
        stage.heightProperty().addListener((o, a, b) -> {
            if (!stage.isMaximized()) {
                Settings.get().windowHeight = b.doubleValue();
            }
        });
        stage.maximizedProperty().addListener((o, a, b) -> Settings.get().maximized = b);

        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.K && e.isControlDown()) {
                openPalette();
            } else if (e.getCode() == KeyCode.F5) {
                refreshAll();
            }
        });
        scene.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) {
                e.acceptTransferModes(TransferMode.COPY);
            }
        });
        scene.setOnDragDropped(this::handleDrop);
    }

    public void requestClose() {
        Settings s = Settings.get();
        s.save();
        switch (s.closeBehaviour == null ? "keep" : s.closeBehaviour) {
            case "close" -> {
                LauncherApp.shutdown();
                Platform.exit();
            }
            case "minimize" -> stage.setIconified(true);
            default -> {
                if (LauncherApp.trayAvailable() && s.trayEnabled) {
                    stage.hide();
                } else {
                    stage.setIconified(true);
                }
            }
        }
        if (Settings.get().trayEnabled) {
            LauncherApp.updateTray();
        }
    }

    private void handleDrop(javafx.scene.input.DragEvent event) {
        Dragboard board = event.getDragboard();
        if (!board.hasFiles()) {
            return;
        }
        event.setDropCompleted(true);
        List<Path> files = board.getFiles().stream().map(java.io.File::toPath).toList();
        Profile profile = ProfileStore.get().selected();
        Ui.background("Dropped files", () -> {
            for (Path file : files) {
                String name = file.getFileName().toString().toLowerCase();
                if (name.endsWith(".jar")) {
                    if (profile != null) {
                        io.lumen.launcher.mods.ModManager.add(profile, file);
                    }
                } else if (name.endsWith(".mrpack")) {
                    io.lumen.launcher.mods.Modpack.importMrpack(file, null, new Progress());
                } else if (name.endsWith(".zip") && profile != null) {
                    if (zipHas(file, "modrinth.index.json")) {
                        io.lumen.launcher.mods.Modpack.importMrpack(file, null, new Progress());
                    } else if (zipHas(file, "level.dat")) {
                        io.lumen.launcher.content.Worlds.restore(profile,
                                file, file.getFileName().toString().replace(".zip", ""));
                    } else {
                        java.nio.file.Files.copy(file, profile.resourcePacksDir()
                                .resolve(file.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
            Platform.runLater(() -> {
                toast("Files added to " + (profile == null ? "the launcher" : profile.name));
                refreshAll();
            });
            return null;
        }, null);
        event.consume();
    }

    private static boolean zipHas(Path zip, String entry) {
        try (var zf = new java.util.zip.ZipFile(zip.toFile())) {
            return zf.getEntry(entry) != null;
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ pages

    public void showPage(String id) {
        showPage(id, null);
    }

    private void showPage(String id, Supplier<Node> factory) {
        Node page = pages.get(id);
        if (page == null && factory != null) {
            try {
                page = factory.get();
            } catch (Throwable t) {
                Logs.get().error("Page {} failed", id, t);
                page = new VBox(Ui.label("This page failed to load.", "subtitle"),
                        Ui.label(String.valueOf(t), "muted"));
            }
            pages.put(id, page);
        }
        if (page == null) {
            return;
        }
        activePage = id;
        pageHost.getChildren().setAll(page);
        if (page instanceof Refreshable r) {
            try {
                r.refresh();
            } catch (Exception e) {
                Logs.get().warn("Refresh {} failed: {}", id, e.toString());
            }
        }
        pageTitle.setText(titleFor(id));
        // Home has its own big profile card, so the page title is not needed there.
        boolean home = "home".equals(id);
        pageTitle.setVisible(!home);
        pageTitle.setManaged(!home);
        for (var e : navButtons.entrySet()) {
            e.getValue().getStyleClass().remove("active");
            if (e.getKey().equals(id)) {
                e.getValue().getStyleClass().add("active");
            }
        }
        if (Settings.get().animations) {
            page.setOpacity(0);
            javafx.animation.FadeTransition fade = new javafx.animation.FadeTransition(
                    Duration.millis(150), page);
            fade.setToValue(1);
            fade.play();
        }
        if (!id.equals("home")) {
            applyBackground();
        }
    }

    private String titleFor(String id) {
        return switch (id) {
            case "home" -> "Home";
            case "profiles" -> "Profiles";
            case "versions" -> "Versions";
            case "mods" -> "Mods & content";
            case "worlds" -> "Worlds";
            case "screenshots" -> "Screenshots";
            case "servers" -> "Servers";
            case "music" -> "Music";
            case "accounts" -> "Accounts";
            case "stats" -> "Stats";
            case "settings" -> "Settings";
            case "gamelog" -> "Game log";
            default -> id.replace("plugin:", "");
        };
    }

    public String activePage() {
        return activePage;
    }

    /** The page that is shown now. Used by the UI test. */
    Node currentPage() {
        return pageHost.getChildren().isEmpty() ? null : pageHost.getChildren().get(0);
    }

    public void refreshAll() {
        for (Node page : pages.values()) {
            if (page instanceof Refreshable r) {
                try {
                    r.refresh();
                } catch (Exception ignored) {
                }
            }
        }
        refreshAccountChip();
        applyBackground();
    }

    // ------------------------------------------------------------------ launch

    public void launchSelected() {
        launch(ProfileStore.get().selected(), null);
    }

    public void launch(Profile profile, String server) {
        LaunchService.GameSession running = LaunchService.active();
        if (running != null && running.isRunning()) {
            toast("Minecraft is already running.");
            showGameLog();
            return;
        }
        if (profile == null) {
            Ui.error("No profile", "Create a profile first.");
            return;
        }
        if (profile.versionId == null || profile.versionId.isBlank()) {
            Ui.error("No version", "Pick a Minecraft version for this profile first.");
            return;
        }
        Account account = AccountStore.get().selected();
        if (account == null) {
            account = AccountStore.get().addOffline("Player", "", "classic");
        }
        Progress progress = new Progress();
        progress.reset("Checking files");
        setCurrentProgress(progress);
        showProgress("Checking game files");
        final Account acc = account;
        final Profile prof = profile;
        final boolean[] cancelled = {false};
        Thread worker = new Thread(() -> {
            try {
                VersionJson version = VersionService.merged(prof.versionId);
                if (!VersionFiles.readyToLaunch(version, prof.versionId)) {
                    VersionFiles.install(version, prof.versionId, progress,
                            Settings.get().downloadThreads, () -> cancelled[0]);
                }
                progress.stage = "Finding Java";
                JavaManager.JavaInstall java = JavaManager.resolve(prof, version, progress);
                progress.stage = "Starting Minecraft";
                LaunchService.GameSession session = LaunchService.launch(prof, acc, version, java, server,
                        line -> {
                            GameLogView w = logView;
                            if (w != null) {
                                w.append(line);
                            }
                        });
                Platform.runLater(() -> {
                    hideProgress();
                    if (Settings.get().minimizeOnLaunch) {
                        stage.setIconified(true);
                    } else {
                        showGameLog();
                    }
                    MusicPlayer.get().fadeOutAndPause(1200);
                    DiscordRpc.get().update(prof.name, "Minecraft " + prof.versionId);
                    io.lumen.launcher.plugins.PluginHost.fireLaunch(prof.id, prof.versionId);
                    io.lumen.launcher.plugins.PluginHost.LOADED.size();
                });
                LaunchService.onExit(session, done -> {
                    Platform.runLater(() -> {
                        MusicPlayer.get().resumeAfterGame();
                        DiscordRpc.get().update("In the launcher", "Idle");
                        io.lumen.launcher.plugins.PluginHost.fireExit(prof.id, done.exitCode);
                        toast("Minecraft closed. Played " + io.lumen.launcher.core.Fs.humanPlaytime(
                                done.secondsPlayed()) + ".");
                        if (done.crash != null && done.crash.crashed()) {
                            showCrash(done.crash, prof);
                        }
                        refreshAll();
                    });
                });
            } catch (Throwable e) {
                Platform.runLater(() -> {
                    hideProgress();
                    Ui.error("Minecraft did not start", Ui.friendly(e));
                });
            }
        }, "launch");
        worker.setDaemon(true);
        worker.start();
    }

    /** Show the live game log inside the main window. */
    private void showGameLog() {
        LaunchService.GameSession session = LaunchService.active();
        if (session == null) {
            return;
        }
        if (logView == null) {
            logView = new GameLogView();
        }
        logView.bind(session);
        pages.put("gamelog", logView);
        showPage("gamelog");
    }

    public void showCrash(CrashAnalyzer.CrashReport report, Profile profile) {
        javafx.scene.control.Dialog<javafx.scene.control.ButtonType> dialog =
                new javafx.scene.control.Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle("Minecraft stopped");
        Label title = Ui.label(report.title(), "subtitle");
        Label explanation = Ui.label(report.explanation(), "small");
        explanation.setWrapText(true);
        Label fixHint = Ui.label(fixHint(report.fix(), profile), "muted", "small");
        fixHint.setWrapText(true);
        javafx.scene.control.TextArea area = new javafx.scene.control.TextArea(report.asText());
        area.setEditable(false);
        area.setWrapText(true);
        area.setPrefRowCount(7);
        area.setPrefHeight(150);
        VBox box = new VBox(10, title, explanation, fixHint, area);
        box.setPrefWidth(560);
        dialog.getDialogPane().setContent(box);
        javafx.scene.control.ButtonType fix = report.fix() == CrashAnalyzer.Fix.NONE || profile == null
                ? null : new javafx.scene.control.ButtonType("Fix it");
        javafx.scene.control.ButtonType copy = new javafx.scene.control.ButtonType("Copy report");
        if (fix != null) {
            dialog.getDialogPane().getButtonTypes().addAll(fix, copy,
                    javafx.scene.control.ButtonType.CLOSE);
            Node fixButton = dialog.getDialogPane().lookupButton(fix);
            if (fixButton != null) {
                fixButton.getStyleClass().add("primary");
            }
        } else {
            dialog.getDialogPane().getButtonTypes().addAll(copy, javafx.scene.control.ButtonType.CLOSE);
        }
        dialog.showAndWait().ifPresent(bt -> {
            if (bt == copy) {
                ClipboardContent content = new ClipboardContent();
                content.putString(report.asText());
                Clipboard.getSystemClipboard().setContent(content);
                toast("Crash report copied.");
            } else if (fix != null && bt == fix) {
                applyFix(report.fix(), profile);
            }
        });
    }

    /** Plain words for what the "Fix it" button will do. */
    private String fixHint(CrashAnalyzer.Fix fix, Profile profile) {
        if (fix == CrashAnalyzer.Fix.NONE) {
            return "Copy the report and share it with the mod or launcher author.";
        }
        if (profile == null) {
            return "Open a profile to use the fix.";
        }
        return switch (fix) {
            case RAISE_RAM -> "Fix it will raise the memory of " + profile.name + " to "
                    + Math.min(32768, Math.max(profile.ramMb + 2048, 6144)) + " MB.";
            case DISABLE_MODS -> "Fix it will turn off all mods in " + profile.name + ".";
            case VERIFY_FILES -> "Fix it will check and download the game files of " + profile.name + " again.";
            case RESET_JAVA -> "Fix it will set Java back to automatic for " + profile.name + ".";
            case OPEN_ACCOUNTS -> "Fix it will open the Accounts page.";
            default -> "";
        };
    }

    private void applyFix(CrashAnalyzer.Fix fix, Profile profile) {
        if (profile == null) {
            return;
        }
        switch (fix) {
            case RAISE_RAM -> {
                int mb = Math.min(32768, Math.max(profile.ramMb + 2048, 6144));
                profile.ramMb = mb;
                ProfileStore.get().save();
                toast("Memory raised to " + mb + " MB for " + profile.name + ". Press Play to try again.");
                refreshAll();
            }
            case DISABLE_MODS -> {
                io.lumen.launcher.mods.ModManager.disableAll(profile);
                toast("All mods disabled for " + profile.name + ". Press Play to try again.");
                refreshAll();
            }
            case VERIFY_FILES -> {
                toast("Checking the game files of " + profile.name + "...");
                Ui.background("Repair game files", () -> {
                    LaunchService.prepare(profile, new Progress());
                    return null;
                }, x -> {
                    toast("Game files are repaired. Press Play to try again.");
                    refreshAll();
                });
            }
            case RESET_JAVA -> {
                profile.javaPath = "";
                Settings.get().javaPathOverride = "";
                ProfileStore.get().save();
                Settings.get().save();
                toast("Java set to automatic for " + profile.name + ". Press Play to try again.");
            }
            case OPEN_ACCOUNTS -> showPage("accounts");
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ progress

    private void showProgress(String initial) {
        ProgressBar bar = new ProgressBar(0);
        bar.setPrefWidth(420);
        Label stageLabel = Ui.label(initial, "subtitle");
        Label detail = Ui.label("", "muted", "small");
        Button hide = Ui.button("Hide", null, this::hideProgress);
        VBox box = Ui.card(stageLabel, bar, detail, Ui.row(10, hide));
        box.setMaxWidth(520);
        box.setStyle(box.getStyle() + "-fx-background-color: rgba(10,10,18,0.92); -fx-padding: 20px;");
        progressBox.getChildren().setAll(box);
        if (!overlay.getChildren().contains(progressBox)) {
            overlay.getChildren().add(progressBox);
        }
        Timeline timeline = new Timeline(new KeyFrame(Duration.millis(250), e -> {
            Progress p = currentProgress;
            if (p == null) {
                return;
            }
            bar.setProgress(p.fraction());
            String stage = p.stage == null || p.stage.isBlank() ? initial : p.stage;
            stageLabel.setText(stage);
            detail.setText(String.format("%.1f%%  ·  %.1f MB/s  ·  ETA %s  ·  %d/%d files",
                    p.fraction() * 100, p.speedBytesPerSecond() / 1048576.0,
                    p.etaSeconds() < 0 ? "?" : p.etaSeconds() + "s",
                    p.doneFiles.get(), p.totalFiles.get()));
        }));
        timeline.setCycleCount(Timeline.INDEFINITE);
        timeline.play();
        progressBox.setUserData(timeline);
    }

    private volatile Progress currentProgress;

    private void hideProgress() {
        if (progressBox.getUserData() instanceof Timeline t) {
            t.stop();
        }
        overlay.getChildren().remove(progressBox);
    }

    // ------------------------------------------------------------------ chrome

    private void buildMusicBar() {
        Timeline vis = new Timeline(new KeyFrame(Duration.millis(60), e -> drawSpectrum()));
        vis.setCycleCount(Timeline.INDEFINITE);
        vis.play();
        updateMusicLabel();
    }

    private void drawSpectrum() {
        GraphicsContext g = spectrumCanvas.getGraphicsContext2D();
        g.clearRect(0, 0, spectrumCanvas.getWidth(), spectrumCanvas.getHeight());
        float[] peaks = MusicPlayer.get().spectrum();
        double w = spectrumCanvas.getWidth() / 28.0;
        for (int i = 0; i < 28; i++) {
            double v = peaks[Math.min(peaks.length - 1, i * 2)] * spectrumCanvas.getHeight();
            if (MusicPlayer.get().isPlaying()) {
                g.setFill(Color.web(Settings.get().accent));
            } else {
                g.setFill(Color.web("#4a4a5a"));
            }
            g.fillRect(i * w, spectrumCanvas.getHeight() - v, w - 2, v);
        }
    }

    private void updateMusicLabel() {
        String now = MusicPlayer.get().nowPlaying();
        musicLabel.setText(now == null || now.isBlank() ? "No music" : now);
    }

    private void updateNetworkBadge() {
        boolean online = Net.isOnline();
        offlineBadge.setVisible(!online);
        offlineBadge.setManaged(!online);
    }

    public void refreshAccountChip() {
        Account account = AccountStore.get().selected();
        accountChip.setText(account == null ? "No account" : account.username);
    }

    public void applyBackground() {
        Settings s = Settings.get();
        Profile profile = ProfileStore.get().selected();
        Path source = null;
        Path slideshow = null;
        if (s.useProfileBackground && profile != null && profile.backgroundPath != null
                && !profile.backgroundPath.isBlank()) {
            source = Path.of(profile.backgroundPath);
        } else if (s.backgroundPath != null && !s.backgroundPath.isBlank()) {
            source = Path.of(s.backgroundPath);
        }
        if (s.slideshowFolder != null && !s.slideshowFolder.isBlank()) {
            slideshow = Path.of(s.slideshowFolder);
        }
        background.apply(source, slideshow);
        if (profile != null) {
            accountChip.setTooltip(new Tooltip(profile.name + " · " + profile.versionId));
        }
    }

    public void toast(String message) {
        Label toast = Ui.label(message, "toast");
        toast.setStyle("-fx-background-color: rgba(20,20,30,0.92); -fx-text-fill: white;"
                + "-fx-background-radius: 10px; -fx-padding: 10px 16px;");
        overlay.getChildren().add(toast);
        javafx.animation.FadeTransition fade = new javafx.animation.FadeTransition(Duration.millis(220), toast);
        fade.setFromValue(0);
        fade.setToValue(1);
        fade.play();
        Timeline hide = new Timeline(new KeyFrame(Duration.seconds(3.4), e -> {
            javafx.animation.FadeTransition out = new javafx.animation.FadeTransition(
                    Duration.millis(260), toast);
            out.setToValue(0);
            out.setOnFinished(x -> overlay.getChildren().remove(toast));
            out.play();
        }));
        hide.play();
    }

    private void openPalette() {
        Palette.show(this);
    }

    private void startOverlayAnimation() {
        Timeline tick = new Timeline(new KeyFrame(Duration.seconds(0.5), e -> frame++));
        tick.setCycleCount(Timeline.INDEFINITE);
        tick.play();
    }

    public Stage stage() {
        return stage;
    }

    public BackgroundView backgroundView() {
        return background;
    }

    public void addParticleLayer() {
        if (!getChildren().contains(particleCanvas)) {
            getChildren().add(particleCanvas);
        }
    }

    public Canvas particles() {
        return particleCanvas;
    }

    public GameLogView gameLog() {
        return logView;
    }

    public void setCurrentProgress(Progress progress) {
        this.currentProgress = progress;
    }

    public Progress currentProgress() {
        return currentProgress;
    }

    public List<String> recentServers() {
        return Servers.get().recent(4).stream().map(s -> s.name).toList();
    }
}
