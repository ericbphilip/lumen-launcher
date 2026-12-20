package io.lumen.launcher.ui;

import io.lumen.launcher.auth.AccountStore;
import io.lumen.launcher.content.ServerPing;
import io.lumen.launcher.content.Servers;
import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Fs;
import io.lumen.launcher.core.Json;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.core.Net;
import io.lumen.launcher.core.Settings;
import io.lumen.launcher.launch.LaunchService;
import io.lumen.launcher.launch.PlaytimeStore;
import io.lumen.launcher.model.Account;
import io.lumen.launcher.profiles.Profile;
import io.lumen.launcher.profiles.ProfileStore;
import io.lumen.launcher.versions.VersionService;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Big play card plus small widgets. */
public class HomePage extends VBox implements Refreshable {
    private final MainView app;
    private final VBox hero = new VBox(14);
    private final javafx.scene.canvas.Canvas heroCanvas = new javafx.scene.canvas.Canvas();
    private final ComboBox<Profile> profileBox = new ComboBox<>();
    private final Label nameLabel = Ui.label("Profile", "h1");
    private final Label metaLabel = Ui.label("", "muted");
    private final Label playtimeLabel = Ui.label("", "muted", "small");
    private final StackPane avatar = new StackPane();
    private final javafx.scene.canvas.Canvas avatarCanvas = new javafx.scene.canvas.Canvas(74, 74);
    private final Button playButton = new Button("PLAY");
    private final HBox details = new HBox(12);
    private final HBox widgets = new HBox(14);
    private final Label accountLabel = Ui.label("", "chip");
    private Button bannerButton;

    public HomePage(MainView app) {
        super(16);
        this.app = app;
        setPadding(new Insets(0));
        hero.getStyleClass().add("hero");
        hero.setMaxWidth(Double.MAX_VALUE);
        StackPane heroPane = new StackPane(heroCanvas, hero);
        heroPane.getStyleClass().add("hero-wrap");
        // The canvas follows the card size but must not feed back into layout,
        // or the page grows without end and the UI freezes.
        heroCanvas.setManaged(false);
        heroCanvas.widthProperty().bind(heroPane.widthProperty());
        heroCanvas.heightProperty().bind(heroPane.heightProperty());
        heroCanvas.widthProperty().addListener(o -> drawHero());
        heroCanvas.heightProperty().addListener(o -> drawHero());
        heroPane.setMinWidth(0);
        heroPane.setMinHeight(200);
        VBox.setVgrow(heroPane, Priority.ALWAYS);
        hero.setAlignment(Pos.CENTER_LEFT);
        Ui.round(heroPane, 10);
        profileBox.setPrefWidth(260);
        playButton.getStyleClass().add("play-button");
        playButton.setGraphic(Ui.icon(FontAwesomeSolid.PLAY, 18));
        playButton.setOnAction(e -> app.launch(profileBox.getValue(), null));

        avatar.setMinSize(74, 74);
        avatar.setMaxSize(74, 74);
        avatar.getStyleClass().add("hero-avatar");
        bannerButton = Ui.iconButton(FontAwesomeSolid.IMAGE, "Change banner background",
                this::cycleBanner);
        bannerButton.setFocusTraversable(false);
        HBox top = new HBox(18, avatar, new VBox(6, nameLabel, metaLabel, playtimeLabel),
                Ui.spacer(), bannerButton, playButton);
        top.setAlignment(Pos.CENTER_LEFT);
        HBox bottom = new HBox(10, Ui.label("Profile", "muted", "small"), profileBox,
                Ui.spacer(), accountLabel,
                Ui.button("Edit", FontAwesomeSolid.PEN, () -> {
                    Profile p = profileBox.getValue();
                    if (p != null) {
                        app.showPage("profiles");
                    }
                }),
                Ui.button("Folder", FontAwesomeSolid.FOLDER_OPEN, () -> {
                    Profile p = profileBox.getValue();
                    if (p != null) {
                        p.ensureFolders();
                        Ui.open(p.gameDir());
                    }
                }));
        bottom.setAlignment(Pos.CENTER_LEFT);
        hero.getChildren().addAll(top, bottom);
        profileBox.setOnAction(e -> {
            Profile p = profileBox.getValue();
            if (p != null) {
                ProfileStore.get().selectedId = p.id;
                ProfileStore.get().save();
                updateHero(p);
                app.applyBackground();
            }
        });
        details.setAlignment(Pos.TOP_LEFT);
        widgets.setAlignment(Pos.TOP_LEFT);
        widgets.setPrefHeight(200);
        widgets.setMinHeight(190);
        getChildren().addAll(heroPane, details, tipStrip(), noticeStrip(), widgets);
        updateBannerTooltip();
        refresh();
    }

    @Override
    public void refresh() {
        ProfileStore store = ProfileStore.get();
        if (store.profiles.isEmpty()) {
            store.ensureDefault();
        }
        Profile selected = store.selected();
        profileBox.getItems().setAll(store.sorted("lastPlayed"));
        if (selected != null) {
            profileBox.getSelectionModel().select(selected);
        }
        updateHero(selected);
        buildWidgets();
    }

    private void updateHero(Profile profile) {
        if (profile == null) {
            nameLabel.setText("No profile yet");
            metaLabel.setText("Create a profile to start.");
            playButton.setDisable(true);
            return;
        }
        playButton.setDisable(false);
        nameLabel.setText(profile.name);
        String loader = profile.loader == null || "vanilla".equals(profile.loader) ? "" : " · " + profile.loader;
        metaLabel.setText("Minecraft " + (profile.versionId.isBlank() ? "not set" : profile.versionId) + loader
                + "  ·  " + profile.ramMb + " MB RAM");
        playtimeLabel.setText("Played " + profile.playtimeLabel());
        buildDetails(profile);
        accountLabel.setText(AccountStore.get().selected() == null ? "No account"
                : AccountStore.get().selected().username);
        avatar.setStyle("-fx-background-color: -bg-3; -fx-background-radius: 6px;");
        Account account = AccountStore.get().selected();
        String skinPath = account == null ? null : account.skinPath;
        if (skinPath != null && !skinPath.isBlank()
                && SkinPreview.drawHead(avatarCanvas.getGraphicsContext2D(), skinPath, 74)) {
            avatar.getChildren().setAll(avatarCanvas);
        } else {
            avatar.getChildren().setAll(Ui.label(initials(profile.name), "h1"));
        }
        if (LaunchService.active() != null && LaunchService.active().isRunning()) {
            playButton.setText("RUNNING");
            playButton.setGraphic(Ui.icon(FontAwesomeSolid.TERMINAL, 16));
        } else {
            playButton.setText("PLAY");
            playButton.setGraphic(Ui.icon(FontAwesomeSolid.PLAY, 18));
        }
    }

    private void buildDetails(Profile profile) {
        if (profile == null) {
            details.getChildren().clear();
            return;
        }
        String version = profile.versionId == null || profile.versionId.isBlank()
                ? "not set" : profile.versionId;
        String loader = profile.loader == null || profile.loader.isBlank() ? "vanilla" : profile.loader;
        int mods = 0;
        try {
            mods = io.lumen.launcher.mods.ModManager.list(profile).size();
        } catch (Exception ignored) {
        }
        int worlds = 0;
        try (var list = Files.list(profile.savesDir())) {
            worlds = (int) list.filter(Files::isDirectory)
                    .filter(dir -> Files.exists(dir.resolve("level.dat"))).count();
        } catch (Exception ignored) {
        }
        details.getChildren().setAll(
                stat("Version", version, FontAwesomeSolid.CUBE),
                stat("Loader", loader, FontAwesomeSolid.PUZZLE_PIECE),
                stat("Mods", String.valueOf(mods), FontAwesomeSolid.PLUG),
                stat("Worlds", String.valueOf(worlds), FontAwesomeSolid.GLOBE),
                stat("Memory", profile.ramMb + " MB", FontAwesomeSolid.MEMORY),
                stat("Played", profile.playtimeLabel(), FontAwesomeSolid.CLOCK));
        for (var node : details.getChildren()) {
            HBox.setHgrow(node, Priority.ALWAYS);
        }
    }

    /** One tip for this launcher session, plus a permanent performance note. */
    private HBox tipStrip() {
        StackPane iconTile = new StackPane(Ui.icon(FontAwesomeSolid.LIGHTBULB, 15));
        iconTile.getStyleClass().add("stat-icon");
        Label title = Ui.label("Tip", "section-head");
        Label tip = Ui.label(io.lumen.launcher.core.Tips.CURRENT, "small");
        tip.setWrapText(true);
        VBox text = new VBox(2, title, tip);
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox box = new HBox(12, iconTile, text);
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("tip-strip");
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    private static HBox noticeStrip() {
        HBox box = new HBox(10);
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("notice-strip");
        box.setMaxWidth(Double.MAX_VALUE);
        Label text = Ui.label("It is recommended to turn off VSync & limit your fps to 200+ "
                + "for the best experience.", "small");
        text.setWrapText(true);
        HBox.setHgrow(text, Priority.ALWAYS);
        box.getChildren().addAll(Ui.icon(FontAwesomeSolid.BOLT, 13), text);
        return box;
    }

    private HBox stat(String title, String value, FontAwesomeSolid icon) {
        StackPane iconTile = new StackPane(Ui.icon(icon, 15));
        iconTile.getStyleClass().add("stat-icon");
        VBox text = new VBox(2, Ui.label(title, "muted", "small"), Ui.label(value, "stat-value"));
        HBox box = new HBox(12, iconTile, text);
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("stat");
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    private void buildWidgets() {
        widgets.getChildren().setAll(recentCard(), timeCard(), serverCard(), newsCard());
        for (var node : widgets.getChildren()) {
            HBox.setHgrow(node, Priority.ALWAYS);
        }
    }

    /** A colour set for the hand-drawn blocky landscape behind the profile card. */
    private record BannerTheme(String id, String name, String skyTop, String skyMid, String skyBottom,
                               String sun, String cloud, String hillFar, String hillMid, String hillNear,
                               boolean stars) {
    }

    private static final BannerTheme[] BANNERS = {
            new BannerTheme("dusk", "Dusk", "#191510", "#2b2216", "#3d2c15", "#e5a23c", "#54421f",
                    "#352914", "#261e11", "#19140c", false),
            new BannerTheme("night", "Night", "#070b17", "#101829", "#1a2438", "#cfd8f0", "#2a3350",
                    "#1a2238", "#131a2c", "#0c1120", true),
            new BannerTheme("sunrise", "Sunrise", "#24141f", "#5a2b2a", "#a8532e", "#ffcf7a", "#8a3f2e",
                    "#4a2a2f", "#33202a", "#21141c", false),
            new BannerTheme("ocean", "Ocean", "#081824", "#123247", "#1f5068", "#7fd6e8", "#2e5a70",
                    "#163a4e", "#102b3b", "#0a1d29", false),
            new BannerTheme("forest", "Forest", "#0f1c0d", "#1c3016", "#2c4620", "#d8e07a", "#3c5a2a",
                    "#24401c", "#1a3015", "#11210e", false),
            new BannerTheme("amethyst", "Amethyst", "#150e27", "#281a45", "#3e2a63", "#c9a0ff", "#4a3870",
                    "#34245a", "#261a44", "#1a1130", true),
            new BannerTheme("snow", "Snow", "#172029", "#2b3a48", "#4a5f70", "#e8f2ff", "#6c8092",
                    "#566b7e", "#3f5263", "#2a3845", false)};

    private static BannerTheme currentBanner() {
        String id = Settings.get().heroBanner;
        for (BannerTheme t : BANNERS) {
            if (t.id().equalsIgnoreCase(id)) {
                return t;
            }
        }
        return BANNERS[0];
    }

    private void cycleBanner() {
        BannerTheme now = currentBanner();
        int next = 0;
        for (int i = 0; i < BANNERS.length; i++) {
            if (BANNERS[i] == now) {
                next = (i + 1) % BANNERS.length;
                break;
            }
        }
        Settings.get().heroBanner = BANNERS[next].id();
        Settings.get().save();
        updateBannerTooltip();
        drawHero();
        app.toast("Banner: " + BANNERS[next].name());
    }

    private void updateBannerTooltip() {
        if (bannerButton != null) {
            bannerButton.setTooltip(new javafx.scene.control.Tooltip(
                    "Banner: " + currentBanner().name() + " (click to change)"));
        }
    }

    /** Blocky landscape behind the profile card. Drawn by hand, no image files. */
    private void drawHero() {
        double w = heroCanvas.getWidth();
        double h = heroCanvas.getHeight();
        if (w < 20 || h < 20) {
            return;
        }
        BannerTheme t = currentBanner();
        GraphicsContext g = heroCanvas.getGraphicsContext2D();
        g.clearRect(0, 0, w, h);
        g.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web(t.skyTop())), new Stop(0.6, Color.web(t.skyMid())),
                new Stop(1, Color.web(t.skyBottom()))));
        g.fillRect(0, 0, w, h);
        if (t.stars()) {
            g.setFill(Color.web("#ffffff", 0.45));
            for (int i = 0; i < 46; i++) {
                double x = ((i * 73) % 97) / 97.0 * w;
                double y = ((i * 37) % 53) / 53.0 * (h * 0.55);
                double size = i % 5 == 0 ? 3 : 2;
                g.fillRect(Math.round(x), Math.round(y), size, size);
            }
        }
        // Square pixel sun or moon.
        double sx = w * 0.6;
        double sy = Math.max(18, Math.round(h * 0.14));
        g.setFill(Color.web(t.sun(), 0.10));
        g.fillRect(sx - 36, sy - 36, 104, 104);
        g.setFill(Color.web(t.sun(), 0.20));
        g.fillRect(sx - 18, sy - 18, 68, 68);
        g.setFill(Color.web(t.sun()));
        g.fillRect(sx, sy, 32, 32);
        // Flat block clouds.
        g.setFill(Color.web(t.cloud(), 0.6));
        heroBar(g, w * 0.6 - 90, 42, 58, 6);
        heroBar(g, w * 0.6 - 60, 56, 76, 6);
        heroBar(g, w * 0.6 + 6, 70, 44, 5);
        heroBar(g, w * 0.42, 30, 48, 5);
        heroBar(g, w * 0.44, 42, 68, 5);
        // Three blocky hill layers, far to near.
        heroHills(g, w, h, 0.56, 20, 0.8, t.hillFar(), 14, 3);
        heroHills(g, w, h, 0.72, 16, 1.6, t.hillMid(), 12, 7);
        heroHills(g, w, h, 0.88, 12, 2.5, t.hillNear(), 12, 11);
    }

    private static void heroBar(GraphicsContext g, double x, double y, double w, double h) {
        g.fillRect(Math.round(x), Math.round(y), w, h);
    }

    private static void heroHills(GraphicsContext g, double w, double h, double base, double amp,
                                  double freq, String color, int block, int seed) {
        g.setFill(Color.web(color));
        for (double x = 0; x < w; x += block) {
            double wave = Math.sin(x * 0.012 * freq + seed) * 0.6
                    + Math.sin(x * 0.031 * freq + seed * 2.3) * 0.4;
            double top = h * base - amp * wave;
            top = Math.round(top / 6) * 6;
            g.fillRect(x, top, block, h - top);
        }
    }

    private VBox recentCard() {
        VBox card = Ui.card(Ui.label("Recent profiles", "muted", "section-head"));
        List<Profile> profiles = ProfileStore.get().sorted("lastPlayed");
        int count = 0;
        for (Profile p : profiles) {
            if (count++ >= 3) {
                break;
            }
            Button b = new Button(p.name);
            b.setGraphic(Ui.icon(FontAwesomeSolid.PLAY, 11));
            b.setMaxWidth(Double.MAX_VALUE);
            b.setAlignment(Pos.CENTER_LEFT);
            b.setOnAction(e -> {
                ProfileStore.get().selectedId = p.id;
                app.launch(p, null);
            });
            card.getChildren().add(b);
        }
        if (profiles.isEmpty()) {
            card.getChildren().add(Ui.label("No profiles yet.", "muted", "small"));
        }
        return card;
    }

    private VBox timeCard() {
        PlaytimeStore time = PlaytimeStore.get();
        VBox card = Ui.card(Ui.label("Playtime", "muted", "section-head"),
                Ui.label(Fs.humanPlaytime(time.totalSeconds()), "h1"),
                Ui.label("total playtime", "muted", "small"),
                Ui.label("This week: " + Fs.humanPlaytime(time.secondsLast7Days()), "small"));
        return card;
    }

    private VBox serverCard() {
        VBox card = Ui.card(Ui.label("Servers", "muted", "section-head"));
        List<Servers.Server> servers = Servers.get().sorted();
        if (servers.isEmpty()) {
            card.getChildren().addAll(Ui.label("No servers saved.", "muted", "small"),
                    Ui.button("Add server", FontAwesomeSolid.PLUS, () -> app.showPage("servers")));
            return card;
        }
        for (Servers.Server s : servers.subList(0, Math.min(2, servers.size()))) {
            Label status = Ui.label("…", "muted", "small");
            HBox row = new HBox(8, status, Ui.label(s.name, "small"));
            row.setAlignment(Pos.CENTER_LEFT);
            card.getChildren().add(row);
            Ui.background("ping", () -> ServerPing.ping(s.address, 2500), r -> {
                status.setText(r.online() ? r.players() + "/" + r.max() + " online" : "offline");
                status.getStyleClass().removeAll("muted", "online", "offline");
                status.getStyleClass().add(r.online() ? "online" : "offline");
            });
        }
        return card;
    }

    private VBox newsCard() {
        VBox card = Ui.card(Ui.label("News", "muted", "section-head"));
        card.setMinWidth(320);
        HBox.setHgrow(card, Priority.ALWAYS);
        card.getChildren().addAll(newsItems(3));
        if (Net.isOnline()) {
            fetchNews();
        }
        return card;
    }

    private static List<javafx.scene.Node> newsItems(int count) {
        List<javafx.scene.Node> items = new ArrayList<>();
        try {
            Path file = Dirs.newsCache();
            if (Files.exists(file)) {
                var obj = Json.readTree(file);
                if (obj.isJsonObject() && obj.getAsJsonObject().has("entries")) {
                    var entries = obj.getAsJsonObject().getAsJsonArray("entries");
                    for (int i = 0; i < Math.min(count, entries.size()); i++) {
                        var e = entries.get(i).getAsJsonObject();
                        String title = e.has("title") ? e.get("title").getAsString() : "";
                        if (title.isBlank()) {
                            continue;
                        }
                        HBox row = new HBox(9);
                        row.setAlignment(Pos.TOP_LEFT);
                        row.getStyleClass().add("news-item");
                        Label dot = Ui.label("●", "news-dot");
                        Label text = Ui.label(title, i == 0 ? "news-title" : "small");
                        text.setWrapText(true);
                        row.getChildren().addAll(dot, text);
                        items.add(row);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (items.isEmpty()) {
            items.add(Ui.label("No news yet. Connect once to cache the feed.", "muted", "small"));
        }
        return items;
    }

    private static void fetchNews() {
        Ui.background("news", () -> {
            var res = Net.getJson("https://launchercontent.mojang.com/v2/news.json", 8);
            Json.write(Dirs.newsCache(), res);
            return null;
        }, null);
    }

    private static String initials(String name) {
        if (name == null || name.isBlank()) {
            return "?";
        }
        return name.substring(0, 1).toUpperCase();
    }

    static {
        Invoke.once();
    }

    private static final class Invoke {
        static void once() {
            Logs.get().debug("Home page ready at {}", Instant.now());
        }
    }
}
