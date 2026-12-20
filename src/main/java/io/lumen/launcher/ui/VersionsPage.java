package io.lumen.launcher.ui;

import io.lumen.launcher.core.Fs;
import io.lumen.launcher.core.Settings;
import io.lumen.launcher.download.Progress;
import io.lumen.launcher.download.VersionFiles;
import io.lumen.launcher.model.VersionJson;
import io.lumen.launcher.model.VersionSummary;
import io.lumen.launcher.profiles.Profile;
import io.lumen.launcher.profiles.ProfileStore;
import io.lumen.launcher.versions.Loaders;
import io.lumen.launcher.versions.VersionService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Every Minecraft version plus loader installs. */
public class VersionsPage extends VBox implements Refreshable {
    private final MainView app;
    private final VBox rows = new VBox(6);
    private final Label status = Ui.label("", "muted", "small");
    private String filter = "release";
    private boolean loadingManifest;
    private final List<Button> filters = new ArrayList<>();
    private final ComboBox<String> gameVersion = new ComboBox<>();
    private final ComboBox<String> loaderType = new ComboBox<>();
    private final VBox loaderInfo = new VBox(6);

    public VersionsPage(MainView app) {
        super(10);
        this.app = app;
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        Tab all = new Tab("Minecraft", buildList());
        Tab loaders = new Tab("Loaders", buildLoaders());
        tabs.getTabs().addAll(all, loaders);
        getChildren().add(tabs);
        VBox.setVgrow(tabs, Priority.ALWAYS);
        refresh();
    }

    private VBox buildList() {
        VBox box = new VBox(8);
        HBox bar = new HBox(6);
        bar.getChildren().addAll(filterButton("release", "Releases"), filterButton("snapshot", "Snapshots"),
                filterButton("old", "Old beta / alpha"), filterButton("installed", "Installed"),
                Ui.button("Refresh list", FontAwesomeSolid.SYNC, this::reloadManifest),
                Ui.spacer(), status);
        bar.setAlignment(Pos.CENTER_LEFT);
        ScrollPane scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        box.getChildren().addAll(bar, scroll);
        return box;
    }

    private Button filterButton(String id, String label) {
        Button b = new Button(label);
        b.getStyleClass().add("ghost");
        b.setOnAction(e -> {
            filter = id;
            for (Button other : filters) {
                other.getStyleClass().remove("active");
            }
            b.getStyleClass().add("active");
            rebuild();
        });
        filters.add(b);
        return b;
    }

    private VBox buildLoaders() {
        VBox box = new VBox(12);
        gameVersion.setEditable(true);
        gameVersion.setVisibleRowCount(12);
        gameVersion.setPrefWidth(220);
        gameVersion.setTooltip(new javafx.scene.control.Tooltip(
                "Pick a version from the list, or type one. Forge and NeoForge need an exact version."));
        loaderType.getItems().addAll("Fabric", "Quilt", "Forge", "NeoForge", "OptiFine");
        loaderType.getSelectionModel().select(0);
        loaderType.setTooltip(new javafx.scene.control.Tooltip(
                "Fabric and Quilt are easiest. Forge and NeoForge select a build for you."));
        loaderType.valueProperty().addListener((o, a, b) -> loaderInfo.getChildren().setAll(
                Ui.label(hintFor(b), "muted", "small")));
        Button install = Ui.button("Install loader", FontAwesomeSolid.DOWNLOAD, this::installLoader);
        install.getStyleClass().add("primary");
        install.setTooltip(new javafx.scene.control.Tooltip(
                "Installs the loader, then makes a new profile that uses it."));
        loaderInfo.getChildren().setAll(Ui.label(hintFor(loaderType.getValue()), "muted", "small"));
        box.getChildren().addAll(
                Ui.label("Mod loaders", "subtitle"),
                Ui.label("Pick a Minecraft version and a loader. The launcher makes a new profile for you.",
                        "muted", "small"),
                Ui.row(10, new VBox(4, Ui.label("Minecraft version", "muted", "small"), gameVersion),
                        new VBox(4, Ui.label("Loader", "muted", "small"), loaderType), install),
                loaderInfo);
        return box;
    }

    private static String hintFor(String loader) {
        if (loader == null) {
            return "";
        }
        return switch (loader) {
            case "Fabric" -> "Fabric works with most versions. It is the best first choice for mods.";
            case "Quilt" -> "Quilt is like Fabric. Some Fabric mods work on it too.";
            case "Forge" -> "Forge needs a build for the exact version. Old versions work best.";
            case "NeoForge" -> "NeoForge is for newer versions, from 1.20.2 and up.";
            default -> "OptiFine has no automatic install. Drag its jar onto the launcher.";
        };
    }

    @Override
    public void refresh() {
        List<String> installed = VersionService.localVersions();
        List<String> releases = new ArrayList<>(VersionService.releaseOptions(60));
        if (gameVersion.getItems().isEmpty()) {
            gameVersion.getItems().addAll(releases);
            if (!releases.isEmpty()) {
                gameVersion.getSelectionModel().select(0);
            }
        }
        rebuild();
        status.setText(installed.size() + " installed · " + VersionService.releases().size() + " releases");
        if (VersionService.releases().isEmpty() && !loadingManifest && io.lumen.launcher.core.Net.isOnline()) {
            loadingManifest = true;
            Ui.background("version list", () -> {
                try {
                    VersionService.refresh();
                } catch (Exception ignored) {
                }
                return null;
            }, x -> {
                loadingManifest = false;
                gameVersion.getItems().setAll(VersionService.releaseOptions(60));
                for (String local : VersionService.localVersions()) {
                    if (!gameVersion.getItems().contains(local)) {
                        gameVersion.getItems().add(local);
                    }
                }
                rebuild();
                status.setText(VersionService.localVersions().size() + " installed · "
                        + VersionService.releases().size() + " releases");
            });
        }
    }

    private void reloadManifest() {
        if (loadingManifest) {
            return;
        }
        loadingManifest = true;
        status.setText("Loading the version list…");
        Ui.background("version list", () -> {
            try {
                VersionService.refresh();
            } catch (Exception e) {
                throw new RuntimeException("Could not load the version list. Check your internet.", e);
            }
            return VersionService.releases();
        }, list -> {
            loadingManifest = false;
            gameVersion.getItems().setAll(VersionService.releaseOptions(60));
            rebuild();
            status.setText(VersionService.localVersions().size() + " installed · " + list.size() + " releases");
            app.toast(list.size() + " Minecraft versions loaded.");
        });
    }

    private void rebuild() {
        rows.getChildren().clear();
        if ("installed".equals(filter)) {
            for (String id : VersionService.localVersions()) {
                rows.getChildren().add(versionRow(id, "installed", true));
            }
            if (rows.getChildren().isEmpty()) {
                rows.getChildren().add(Ui.label("No versions installed yet.", "muted"));
            }
            return;
        }
        List<VersionSummary> list = VersionService.versions();
        int shown = 0;
        for (VersionSummary v : list) {
            boolean match = switch (filter) {
                case "snapshot" -> "snapshot".equals(v.type);
                case "old" -> v.type != null && v.type.startsWith("old");
                default -> "release".equals(v.type);
            };
            if (!match) {
                continue;
            }
            if (shown++ > 250) {
                break;
            }
            boolean installed = VersionService.clientInstalled(v.id);
            rows.getChildren().add(versionRow(v.id, v.typeLabel(), installed));
        }
        if (rows.getChildren().isEmpty()) {
            Label empty = Ui.label("No version list yet. Connect to the internet once to cache it.", "muted");
            rows.getChildren().add(empty);
        }
    }

    private HBox versionRow(String id, String type, boolean installed) {
        String custom = customName(id);
        Label name = Ui.label(custom.isBlank() ? id : custom, "subtitle");
        String kindText = custom.isBlank() ? type : id + " · " + type;
        Label kind = Ui.label(kindText + (installed ? " · installed" : ""), "muted", "small");
        HBox buttons = new HBox(6);
        if (!installed) {
            buttons.getChildren().add(Ui.button("Install", FontAwesomeSolid.DOWNLOAD, () -> install(id, false)));
        }
        buttons.getChildren().addAll(
                Ui.iconButton(FontAwesomeSolid.PEN, "Rename this version", () -> rename(id)),
                Ui.button("Play", FontAwesomeSolid.PLAY, () -> install(id, true)));
        HBox row = new HBox(12, new VBox(2, name, kind), Ui.spacer(), buttons);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(10, 12, 10, 12));
        row.getStyleClass().add("card");
        return row;
    }

    private static String customName(String id) {
        String name = Settings.get().versionNames == null ? null : Settings.get().versionNames.get(id);
        return name == null ? "" : name;
    }

    /** A label the player picks, so "fabric-loader-0.20.1-26.3" can read "My Modded World". */
    private void rename(String id) {
        String current = customName(id);
        Ui.prompt("Rename version", "Name for Minecraft " + id + "\nLeave it empty to use the version id again.",
                current).ifPresent(text -> {
            Settings s = Settings.get();
            if (s.versionNames == null) {
                s.versionNames = new java.util.LinkedHashMap<>();
            }
            if (text == null || text.isBlank()) {
                s.versionNames.remove(id);
            } else {
                s.versionNames.put(id, text.trim());
            }
            s.save();
            rebuild();
            app.toast(text == null || text.isBlank() ? "Name cleared for " + id
                    : "Renamed to " + text.trim());
        });
    }

    private void install(String id, boolean play) {
        Ui.background("Install " + id, () -> {
            VersionJson v = VersionService.merged(id);
            Progress progress = new Progress();
            progress.reset("Installing " + id);
            VersionFiles.install(v, id, progress, io.lumen.launcher.core.Settings.get().downloadThreads,
                    () -> false);
            return v;
        }, v -> {
            app.toast("Minecraft " + id + " is ready (" + Fs.humanBytes(Fs.sizeOf(VersionService.dir(id)))
                    + ").");
            if (play) {
                Profile profile = ProfileStore.get().selected();
                if (profile == null) {
                    profile = ProfileStore.get().create("My World", "vanilla", id, "vanilla");
                }
                profile.versionId = id;
                ProfileStore.get().save();
                app.launch(profile, null);
            }
            refresh();
        });
    }

    private void installLoader() {
        String mc = gameVersion.getValue() == null ? "" : gameVersion.getValue().trim();
        String loader = loaderType.getValue();
        if (mc.isBlank() || loader == null) {
            Ui.error("Pick a Minecraft version", "Choose a Minecraft version from the list first.");
            return;
        }
        if ("OptiFine".equals(loader)) {
            Ui.error("OptiFine", "OptiFine has no automatic installer. Download it from optifine.net "
                    + "and drag the jar onto the launcher.");
            return;
        }
        loaderInfo.getChildren().setAll(Ui.label("Installing " + loader + " for " + mc + "…", "muted"));
        final String mcVersion = mc;
        Ui.background("Install " + loader, () -> {
            String id = switch (loader) {
                case "Fabric" -> Loaders.installFabric(mcVersion, null);
                case "Quilt" -> Loaders.installQuilt(mcVersion, null);
                case "Forge" -> Loaders.installForge(mcVersion, new Progress());
                default -> Loaders.installNeoForge(mcVersion, new Progress());
            };
            Profile profile = ProfileStore.get().create(loader + " " + mcVersion, "modded", id,
                    loader.toLowerCase(Locale.ROOT));
            return profile;
        }, profile -> {
            loaderInfo.getChildren().setAll(Ui.label("Ready. New profile: " + profile.name
                    + ". Open Profiles and press Play.", "success"));
            app.toast("Created profile " + profile.name);
            app.refreshAll();
        }, error -> {
            String message = Ui.friendly(error);
            loaderInfo.getChildren().setAll(Ui.label("Install failed. " + message, "muted"));
            Ui.error("Could not install " + loader + " for " + mcVersion, message);
        });
    }
}
