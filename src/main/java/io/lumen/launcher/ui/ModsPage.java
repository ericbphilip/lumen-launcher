package io.lumen.launcher.ui;

import io.lumen.launcher.core.Fs;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.download.Progress;
import io.lumen.launcher.mods.ModManager;
import io.lumen.launcher.mods.Modpack;
import io.lumen.launcher.mods.ModrinthClient;
import io.lumen.launcher.profiles.Profile;
import io.lumen.launcher.profiles.ProfileStore;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.nio.file.Path;
import java.util.List;

/** Installed mods, the Discover placeholder and modpacks. */
public class ModsPage extends VBox implements Refreshable {
    private final MainView app;
    private final ComboBox<Profile> profileBox = new ComboBox<>();
    private final VBox installed = new VBox(6);
    private final Label problems = Ui.label("", "warning", "small");
    private final TabPane tabs = new TabPane();

    public ModsPage(MainView app) {
        super(10);
        this.app = app;
        HBox top = new HBox(10);
        profileBox.setPrefWidth(220);
        profileBox.setOnAction(e -> {
            Profile p = profileBox.getValue();
            if (p != null) {
                ProfileStore.get().selectedId = p.id;
                ProfileStore.get().save();
                rebuild();
            }
        });
        top.getChildren().addAll(Ui.label("Profile", "muted", "small"), profileBox, Ui.spacer(),
                Ui.button("Open folder", FontAwesomeSolid.FOLDER_OPEN, () -> {
                    Profile p = profileBox.getValue();
                    if (p != null) {
                        p.ensureFolders();
                        Ui.open(p.modsDir());
                    }
                }),
                Ui.button("Install file", FontAwesomeSolid.PLUS, this::installFile),
                Ui.button("Safe mode", FontAwesomeSolid.LOCK, () -> {
                    Profile p = profileBox.getValue();
                    if (p != null) {
                        ModManager.disableAll(p);
                        app.toast("All mods disabled for " + p.name);
                        rebuild();
                    }
                }));
        top.setAlignment(Pos.CENTER_LEFT);

        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getTabs().addAll(new Tab("Installed", installedTab()), new Tab("Discover", discoverTab()),
                new Tab("Modpacks", packsTab()));
        VBox.setVgrow(tabs, Priority.ALWAYS);
        getChildren().addAll(top, problems, tabs);
        refresh();
    }

    private ScrollPane installedTab() {
        ScrollPane scroll = new ScrollPane(installed);
        scroll.setFitToWidth(true);
        return scroll;
    }

    private VBox discoverTab() {
        VBox box = new VBox(10);
        box.setAlignment(Pos.CENTER);
        VBox card = Ui.card(
                Ui.label("Coming Soon", "subtitle"),
                Ui.label("Browsing Modrinth mods inside the launcher is not ready yet.", "muted", "small"),
                Ui.label("For now, use Install file on the Installed tab, or import a .mrpack on the Modpacks tab.",
                        "muted", "small"));
        card.setMaxWidth(460);
        card.setAlignment(Pos.CENTER);
        box.getChildren().add(card);
        return box;
    }

    private VBox packsTab() {
        return new VBox(10,
                Ui.label("Modpacks", "subtitle"),
                Ui.label("Import a .mrpack from Modrinth, or export this profile as a modpack.",
                        "muted", "small"),
                Ui.row(10, Ui.button("Import .mrpack", FontAwesomeSolid.DOWNLOAD, () -> {
                    Path file = Ui.fileChooserOpen(app.stage(), "Import modpack", ".mrpack", ".zip");
                    if (file != null) {
                        Ui.background("Import", () -> Modpack.importMrpack(file, null, new Progress()),
                                r -> {
                                    app.toast("Imported " + r.profile().name);
                                    app.refreshAll();
                                });
                    }
                }), Ui.button("Export this profile", FontAwesomeSolid.DOWNLOAD, () -> {
                    Profile p = profileBox.getValue();
                    if (p == null) {
                        Ui.toast("Pick a profile first.");
                        return;
                    }
                    Path file = Ui.saveChooserOpen(app.stage(), "Export modpack",
                            Fs.slug(p.name) + ".mrpack", ".mrpack");
                    if (file != null) {
                        Ui.background("Export", () -> Modpack.export(p, file),
                                path -> app.toast("Saved " + path.getFileName()));
                    }
                })));
    }

    @Override
    public void refresh() {
        profileBox.getItems().setAll(ProfileStore.get().profiles);
        Profile selected = ProfileStore.get().selected();
        if (selected != null) {
            profileBox.getSelectionModel().select(selected);
        }
        rebuild();
    }

    private void rebuild() {
        Profile p = profileBox.getValue();
        installed.getChildren().clear();
        if (p == null) {
            return;
        }
        List<ModManager.ModInfo> mods = ModManager.list(p);
        for (ModManager.ModInfo mod : mods) {
            ToggleButton enabled = new ToggleButton(mod.enabled() ? "ON" : "OFF");
            enabled.setSelected(mod.enabled());
            enabled.setOnAction(e -> {
                try {
                    ModManager.toggle(mod);
                    rebuild();
                } catch (Exception ex) {
                    Ui.error("Mod", ex.getMessage());
                }
            });
            Label title = Ui.label(mod.name(), "small");
            Label meta = Ui.label(mod.id() + " · " + mod.version() + " · " + mod.loader(), "muted", "tiny");
            Button del = Ui.iconButton(FontAwesomeSolid.TRASH, "Delete", () -> Ui.confirm("Delete mod",
                    "Delete " + mod.file() + "?", () -> {
                        try {
                            ModManager.delete(mod);
                            rebuild();
                        } catch (Exception ex) {
                            Ui.error("Delete failed", ex.getMessage());
                        }
                    }));
            HBox row = new HBox(10, enabled, new VBox(2, title, meta), Ui.spacer(), del);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("card-2");
            row.setPadding(new Insets(8, 10, 8, 10));
            installed.getChildren().add(row);
        }
        if (mods.isEmpty()) {
            installed.getChildren().add(Ui.label("No mods in this profile yet.", "muted"));
        } else {
            installed.getChildren().add(Ui.row(8,
                    Ui.button("Reload", FontAwesomeSolid.SYNC, this::rebuild),
                    Ui.button("Enable all", FontAwesomeSolid.CHECK, () -> {
                        ModManager.enableAll(p);
                        rebuild();
                    }),
                    Ui.button("Disable all", FontAwesomeSolid.LOCK, () -> {
                        ModManager.disableAll(p);
                        rebuild();
                    }),
                    Ui.button("Check updates", FontAwesomeSolid.DOWNLOAD, () -> updateAll(p))));
        }
        List<String> found = ModManager.problems(p);
        problems.setText(found.isEmpty() ? "" : "⚠ " + String.join("  ", found));
        problems.setVisible(!found.isEmpty());
        problems.setManaged(!found.isEmpty());
    }

    private void updateAll(Profile p) {
        Ui.background("Checking updates", () -> {
            int updated = 0;
            for (ModManager.ModInfo mod : ModManager.list(p)) {
                try {
                    List<ModrinthClient.FileVersion> versions = ModrinthClient.versions(mod.id(),
                            p.loader, p.versionId);
                    if (versions.isEmpty()) {
                        continue;
                    }
                    var v = versions.get(0);
                    if (!v.file().filename().equals(mod.file().replace(".disabled", ""))) {
                        Path tmp = p.modsDir().resolve(v.file().filename());
                        io.lumen.launcher.download.Downloader.downloadAll(List.of(
                                new io.lumen.launcher.download.Downloader.Job(v.file().filename(),
                                        v.file().url(), tmp, v.file().sha1(), v.file().size())),
                                new Progress(), () -> false, 1);
                        updated++;
                    }
                } catch (Exception e) {
                    Logs.get().debug("Update check failed for {}: {}", mod.id(), e.toString());
                }
            }
            return updated;
        }, count -> {
            app.toast(count == 0 ? "All mods are up to date." : count + " mods updated.");
            rebuild();
        });
    }

    private void installFile() {
        Profile p = profileBox.getValue();
        if (p == null) {
            return;
        }
        Path file = Ui.fileChooserOpen(app.stage(), "Add mod", ".jar");
        if (file == null) {
            return;
        }
        Ui.background("Add mod", () -> {
            ModManager.add(p, file);
            return null;
        }, x -> {
            app.toast("Added " + file.getFileName());
            rebuild();
        });
    }

    private static Label label(String text, String... classes) {
        return Ui.label(text, classes);
    }
}
