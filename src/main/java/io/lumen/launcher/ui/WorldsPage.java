package io.lumen.launcher.ui;

import io.lumen.launcher.content.Worlds;
import io.lumen.launcher.core.Fs;
import io.lumen.launcher.profiles.Profile;
import io.lumen.launcher.profiles.ProfileStore;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.nio.file.Path;
import java.util.List;

/** World list with backups. */
public class WorldsPage extends VBox implements Refreshable {
    private final MainView app;
    private final ComboBox<Profile> profileBox = new ComboBox<>();
    private final VBox list = new VBox(8);
    private final CheckBox autoBackup = new CheckBox("Auto-backup before launch");

    public WorldsPage(MainView app) {
        super(10);
        this.app = app;
        profileBox.setPrefWidth(220);
        profileBox.setOnAction(e -> {
            Profile p = profileBox.getValue();
            if (p != null) {
                ProfileStore.get().selectedId = p.id;
                ProfileStore.get().save();
                autoBackup.setSelected(p.autoBackupWorlds);
                rebuild();
            }
        });
        autoBackup.setOnAction(e -> {
            Profile p = profileBox.getValue();
            if (p != null) {
                p.autoBackupWorlds = autoBackup.isSelected();
                ProfileStore.get().save();
            }
        });
        HBox top = new HBox(10, Ui.label("Profile", "muted", "small"), profileBox, autoBackup, Ui.spacer(),
                Ui.button("Restore backup", FontAwesomeSolid.DOWNLOAD, this::backupDialog),
                Ui.button("Open saves", FontAwesomeSolid.FOLDER_OPEN, () -> {
                    Profile p = profileBox.getValue();
                    if (p != null) {
                        p.ensureFolders();
                        Ui.open(p.savesDir());
                    }
                }));
        top.setAlignment(Pos.CENTER_LEFT);
        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        getChildren().addAll(top, scroll);
        refresh();
    }

    @Override
    public void refresh() {
        profileBox.getItems().setAll(ProfileStore.get().profiles);
        Profile selected = ProfileStore.get().selected();
        if (selected != null) {
            profileBox.getSelectionModel().select(selected);
            autoBackup.setSelected(selected.autoBackupWorlds);
        }
        rebuild();
    }

    private void rebuild() {
        list.getChildren().clear();
        Profile p = profileBox.getValue();
        if (p == null) {
            return;
        }
        List<Worlds.World> worlds = Worlds.list(p);
        for (Worlds.World w : worlds) {
            HBox row = worldRow(p, w);
            list.getChildren().add(row);
        }
        if (worlds.isEmpty()) {
            list.getChildren().add(Ui.label("No worlds in this profile yet. Start the game and create one.",
                    "muted"));
        }
    }

    private HBox worldRow(Profile p, Worlds.World w) {
        Label name = Ui.label(w.name(), "subtitle");
        Label meta = Ui.label(w.gameMode() + " · " + (w.version().isBlank() ? "unknown version" : w.version())
                + " · " + Fs.humanBytes(w.size()) + " · played " + w.playtimeLabel(), "muted", "small");
        HBox buttons = new HBox(6,
                Ui.button("Backup", FontAwesomeSolid.DOWNLOAD, () -> {
                    Ui.background("Backup world", () -> Worlds.backup(p, w),
                            zip -> app.toast("Backup saved: " + zip.getFileName()));
                }),
                Ui.iconButton(FontAwesomeSolid.CLONE, "Duplicate", () -> {
                    Ui.background("Duplicate world", () -> {
                        Worlds.duplicate(p, w);
                        return null;
                    }, x -> rebuild());
                }),
                Ui.iconButton(FontAwesomeSolid.FOLDER_OPEN, "Open folder", () -> Ui.open(w.dir())),
                Ui.iconButton(FontAwesomeSolid.TRASH, "Delete", () -> Ui.confirm("Delete world",
                        "Delete " + w.name() + " forever?", () -> {
                            Ui.background("Delete world", () -> {
                                Worlds.delete(w);
                                return null;
                            }, x -> rebuild());
                        })));
        buttons.setAlignment(Pos.CENTER_RIGHT);
        HBox row = new HBox(12, new VBox(3, name, meta), Ui.spacer(), buttons);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(10, 12, 10, 12));
        row.getStyleClass().add("card");
        return row;
    }

    private void backupDialog() {
        Profile p = profileBox.getValue();
        if (p == null) {
            return;
        }
        Dialog<Boolean> dialog = new Dialog<>();
        dialog.setTitle("Restore a world backup");
        dialog.initOwner(app.stage());
        VBox box = new VBox(8);
        List<Path> backups = Worlds.backups(p);
        if (backups.isEmpty()) {
            box.getChildren().add(Ui.label("No backups yet.", "muted"));
        }
        for (Path zip : backups) {
            HBox row = new HBox(10, Ui.label(zip.getFileName().toString(), "small"), Ui.spacer(),
                    Ui.button("Restore", FontAwesomeSolid.DOWNLOAD, () -> {
                        Ui.background("Restore", () -> {
                            Worlds.restore(p, zip, zip.getFileName().toString().replace(".zip", ""));
                            return null;
                        }, x -> {
                            dialog.setResult(true);
                            dialog.close();
                            rebuild();
                            app.toast("World restored.");
                        });
                    }));
            row.setAlignment(Pos.CENTER_LEFT);
            box.getChildren().add(row);
        }
        ScrollPane scroll = new ScrollPane(box);
        scroll.setFitToWidth(true);
        scroll.setPrefHeight(360);
        dialog.getDialogPane().setContent(scroll);
        dialog.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CLOSE);
        dialog.showAndWait();
    }
}
