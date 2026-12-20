package io.lumen.launcher.ui;

import io.lumen.launcher.content.Importer;
import io.lumen.launcher.core.Fs;
import io.lumen.launcher.core.Net;
import io.lumen.launcher.core.Settings;
import io.lumen.launcher.java.JavaManager;
import io.lumen.launcher.profiles.Profile;
import io.lumen.launcher.profiles.ProfileStore;
import io.lumen.launcher.versions.VersionService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Instances with templates, cloning, icons and per-profile settings. */
public class ProfilesPage extends VBox implements Refreshable {
    private final MainView app;
    private final VBox list = new VBox(10);
    private final ComboBox<String> sort = new ComboBox<>();
    private final Label count = Ui.label("", "muted", "small");

    public ProfilesPage(MainView app) {
        super(12);
        this.app = app;
        sort.getItems().addAll("Last played", "Name", "Playtime", "Newest");
        sort.getSelectionModel().select(0);
        sort.setOnAction(e -> rebuild());
        Button create = Ui.button("New profile", FontAwesomeSolid.PLUS, this::createDialog);
        create.getStyleClass().add("primary");
        HBox toolbar = Ui.row(10, create, Ui.label("Sort", "muted", "small"), sort, count, Ui.spacer(),
                Ui.button("Import launcher data", FontAwesomeSolid.FILE_IMPORT, this::importFromLauncher),
                Ui.button("Import .mrpack", FontAwesomeSolid.DOWNLOAD, this::importPack));
        getChildren().addAll(toolbar, Ui.scroll(list));
        VBox.setVgrow(getChildren().get(1), Priority.ALWAYS);
        refresh();
    }

    @Override
    public void refresh() {
        rebuild();
    }

    private void rebuild() {
        list.getChildren().clear();
        String mode = switch (sort.getSelectionModel().getSelectedIndex()) {
            case 1 -> "name";
            case 2 -> "playtime";
            case 3 -> "created";
            default -> "lastPlayed";
        };
        List<Profile> profiles = ProfileStore.get().sorted(mode);
        count.setText(profiles.size() + " profile" + (profiles.size() == 1 ? "" : "s"));
        for (Profile p : profiles) {
            list.getChildren().add(card(p));
        }
        if (profiles.isEmpty()) {
            list.getChildren().add(Ui.label("No profiles. Create one with the button above.", "muted"));
        }
    }

    private HBox card(Profile p) {
        StackPane avatar = new StackPane(Ui.label(initials(p.name), "h1"));
        avatar.setMinSize(58, 58);
        avatar.setMaxSize(58, 58);
        avatar.setStyle("-fx-background-color: -bg-3; -fx-background-radius: 6px;");
        Label name = Ui.label(p.name, "subtitle");
        Label meta = Ui.label((p.versionId.isBlank() ? "no version" : "Minecraft " + p.versionId)
                + " · " + p.ramMb + " MB · " + p.playtimeLabel(), "muted", "small");
        VBox info = new VBox(4, name, meta);
        if (p.pinned) {
            info.getChildren().add(Ui.label("Pinned", "muted", "small"));
        }
        String group = p.group == null || p.group.isBlank() ? "" : p.group;
        if (!group.isBlank()) {
            info.getChildren().add(Ui.label(group, "chip"));
        }
        HBox buttons = new HBox(6,
                Ui.button("Play", FontAwesomeSolid.PLAY, () -> {
                    ProfileStore.get().selectedId = p.id;
                    ProfileStore.get().save();
                    app.launch(p, null);
                }),
                Ui.iconButton(FontAwesomeSolid.PEN, "Edit", () -> editDialog(p)),
                Ui.iconButton(FontAwesomeSolid.CLONE, "Clone", () -> {
                    ProfileStore.get().clone(p);
                    refresh();
                }),
                Ui.iconButton(FontAwesomeSolid.FOLDER_OPEN, "Open folder", () -> {
                    p.ensureFolders();
                    Ui.open(p.gameDir());
                }),
                Ui.iconButton(FontAwesomeSolid.STAR, p.pinned ? "Unpin" : "Pin", () -> {
                    p.pinned = !p.pinned;
                    ProfileStore.get().save();
                    rebuild();
                }),
                Ui.iconButton(FontAwesomeSolid.TRASH, "Delete", () -> Ui.confirm("Delete profile",
                        "Delete " + p.name + " and its game folder?", () -> {
                            ProfileStore.get().remove(p, true);
                            refresh();
                        })));
        buttons.setAlignment(Pos.CENTER_RIGHT);
        HBox card = new HBox(14, avatar, info, Ui.spacer(), buttons);
        card.setAlignment(Pos.CENTER_LEFT);
        card.getStyleClass().add("card");
        card.setPadding(new Insets(12));
        return card;
    }

    private void createDialog() {
        Dialog<Boolean> dialog = new Dialog<>();
        dialog.setTitle("New profile");
        dialog.initOwner(app.stage());
        TextField name = Ui.field("My world", "");
        ComboBox<ProfileStore.Template> template = new ComboBox<>();
        template.getItems().setAll(ProfileStore.TEMPLATES);
        template.getSelectionModel().select(0);
        template.setMaxWidth(Double.MAX_VALUE);
        template.setVisibleRowCount(8);
        Label templateInfo = Ui.label(template.getValue().description(), "muted", "small");
        template.valueProperty().addListener((o, a, b) -> templateInfo.setText(b == null ? ""
                : b.description() + "  ·  " + b.ramMb() + " MB RAM"));
        ComboBox<String> version = versionBox();
        VBox box = new VBox(10,
                Ui.label("Name", "muted", "small"), name,
                Ui.label("Template", "muted", "small"), template, templateInfo,
                Ui.label("Minecraft version", "muted", "small"), version,
                Ui.label("Templates set memory and JVM flags. You can change everything later.",
                        "muted", "small"));
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getButtonTypes().addAll(javafx.scene.control.ButtonType.CANCEL,
                javafx.scene.control.ButtonType.OK);
        dialog.setResultConverter(bt -> bt == javafx.scene.control.ButtonType.OK);
        if (dialog.showAndWait().orElse(false)) {
            ProfileStore.Template t = template.getValue();
            String v = version.getValue() == null ? "" : version.getValue();
            Profile p = ProfileStore.get().create(name.getText().isBlank() ? "New profile" : name.getText(),
                    t.id(), v, t.loader());
            rebuild();
            if (!"vanilla".equals(t.loader()) && !v.isBlank()) {
                installLoader(p, t.loader(), v);
            } else {
                app.toast("Created profile " + p.name + ".");
            }
        }
    }

    private ComboBox<String> versionBox() {
        ComboBox<String> version = new ComboBox<>();
        version.getItems().addAll(VersionService.releaseOptions(60));
        for (String local : VersionService.localVersions()) {
            if (!version.getItems().contains(local)) {
                version.getItems().add(local);
            }
        }
        version.getSelectionModel().select(0);
        version.setEditable(true);
        version.setMaxWidth(Double.MAX_VALUE);
        version.setVisibleRowCount(12);
        if (Net.isOnline()) {
            Ui.background("version list", () -> {
                try {
                    VersionService.refresh();
                } catch (Exception ignored) {
                }
                return VersionService.releases();
            }, list -> {
                for (String id : list) {
                    if (!version.getItems().contains(id)) {
                        version.getItems().add(id);
                    }
                }
            });
        }
        return version;
    }

    private void installLoader(Profile p, String loader, String version) {
        Ui.background("Install " + loader, () -> {
            String id = switch (loader) {
                case "fabric" -> io.lumen.launcher.versions.Loaders.installFabric(version, null);
                case "quilt" -> io.lumen.launcher.versions.Loaders.installQuilt(version, null);
                case "forge" -> io.lumen.launcher.versions.Loaders.installForge(version,
                        new io.lumen.launcher.download.Progress());
                case "neoforge" -> io.lumen.launcher.versions.Loaders.installNeoForge(version,
                        new io.lumen.launcher.download.Progress());
                default -> version;
            };
            p.versionId = id;
            p.loader = loader;
            ProfileStore.get().save();
            return null;
        }, x -> {
            app.toast(loader + " is ready for Minecraft " + version);
            refresh();
        });
    }

    private void editDialog(Profile p) {
        Dialog<Boolean> dialog = new Dialog<>();
        dialog.setTitle("Edit " + p.name);
        dialog.initOwner(app.stage());
        TextField name = Ui.field("Name", p.name);
        ComboBox<String> version = versionBox();
        version.getSelectionModel().select(p.versionId);
        if (version.getSelectionModel().isEmpty()) {
            version.setValue(p.versionId);
        }
        Spinner<Integer> ram = new Spinner<>(1024, 32768, Math.max(1024, p.ramMb), 512);
        Spinner<Integer> width = new Spinner<>(320, 7680, p.width, 10);
        Spinner<Integer> height = new Spinner<>(240, 4320, p.height, 10);
        CheckBox fullscreen = new CheckBox("Fullscreen");
        fullscreen.setSelected(p.fullscreen);
        TextField jvm = Ui.field("JVM arguments", p.jvmArgs);
        TextField javaPath = Ui.field("Custom Java path (empty = automatic)", p.javaPath);
        TextField group = Ui.field("Group", p.group);
        TextField pre = Ui.field("Pre-launch command", p.preLaunch);
        TextField post = Ui.field("Post-exit command", p.postExit);
        TextArea notes = new TextArea(p.notes);
        notes.setPrefRowCount(3);
        VBox box = new VBox(8,
                Ui.label("Name", "muted", "small"), name,
                Ui.label("Minecraft version", "muted", "small"), version,
                Ui.row(10, new VBox(4, Ui.label("Memory (MB)", "muted", "small"), ram),
                        new VBox(4, Ui.label("Width", "muted", "small"), width),
                        new VBox(4, Ui.label("Height", "muted", "small"), height), fullscreen),
                Ui.label("JVM arguments", "muted", "small"), jvm,
                Ui.label("Java path", "muted", "small"), Ui.row(8, javaPath,
                        Ui.button("Detect", FontAwesomeSolid.SYNC, () -> {
                            var list = JavaManager.installed(true);
                            if (list.isEmpty()) {
                                Ui.toast("No Java found. The launcher downloads Java when needed.");
                            } else {
                                javaPath.setText(list.get(0).exe().toString());
                            }
                        })),
                Ui.label("Group", "muted", "small"), group,
                Ui.label("Pre-launch / post-exit", "muted", "small"), pre, post,
                Ui.label("Notes", "muted", "small"), notes);
        ScrollPane scroll = new ScrollPane(box);
        scroll.setFitToWidth(true);
        scroll.setPrefHeight(560);
        dialog.getDialogPane().setContent(scroll);
        dialog.getDialogPane().getButtonTypes().addAll(javafx.scene.control.ButtonType.CANCEL,
                javafx.scene.control.ButtonType.OK);
        dialog.setResultConverter(bt -> bt == javafx.scene.control.ButtonType.OK);
        if (dialog.showAndWait().orElse(false)) {
            p.name = name.getText().isBlank() ? p.name : name.getText();
            p.versionId = version.getValue() == null ? p.versionId : version.getValue();
            p.ramMb = ram.getValue();
            p.width = width.getValue();
            p.height = height.getValue();
            p.fullscreen = fullscreen.isSelected();
            p.jvmArgs = jvm.getText();
            p.javaPath = javaPath.getText();
            p.group = group.getText();
            p.preLaunch = pre.getText();
            p.postExit = post.getText();
            p.notes = notes.getText();
            ProfileStore.get().save();
            refresh();
            app.refreshAll();
        }
    }

    /** Finds .minecraft folders from other launchers and copies mods, worlds and servers. */
    private void importFromLauncher() {
        Dialog<Boolean> dialog = new Dialog<>();
        dialog.setTitle("Import from another launcher");
        dialog.initOwner(app.stage());
        List<Importer.Found> found = new ArrayList<>(Importer.detect());
        List<CheckBox> boxes = new ArrayList<>();
        VBox listBox = new VBox(8);
        Label status = Ui.label("", "muted", "small");
        status.setWrapText(true);
        Runnable fill = new Runnable() {
            @Override
            public void run() {
                listBox.getChildren().clear();
                boxes.clear();
                for (Importer.Found f : found) {
                    CheckBox cb = new CheckBox(f.label() + "  ·  " + f.summary());
                    cb.setSelected(true);
                    cb.setTooltip(new javafx.scene.control.Tooltip(f.gameDir().toString()));
                    HBox row = new HBox(8, cb, Ui.spacer(),
                            Ui.iconButton(FontAwesomeSolid.FOLDER_OPEN, "Open folder", () -> Ui.open(f.gameDir())));
                    row.setAlignment(Pos.CENTER_LEFT);
                    boxes.add(cb);
                    listBox.getChildren().add(row);
                }
                if (found.isEmpty()) {
                    listBox.getChildren().add(Ui.label("No .minecraft folders found yet.", "muted"));
                }
                status.setText(found.isEmpty()
                        ? "Use Choose folder to pick a .minecraft folder from any launcher."
                        : "Each one becomes a new profile with its mods, worlds and server list. "
                        + "Your old files stay where they are.");
            }
        };
        fill.run();
        Button choose = Ui.button("Choose folder", FontAwesomeSolid.FOLDER_OPEN, () -> {
            Path dir = Ui.folderChooserOpen(app.stage(), "Choose a .minecraft folder");
            if (dir == null) {
                return;
            }
            Importer.Found extra = Importer.inspect(dir, "Folder",
                    dir.getFileName() == null ? "Profile" : dir.getFileName().toString());
            if (extra == null) {
                Ui.notify("That folder does not look like a .minecraft folder.");
                return;
            }
            if (found.stream().noneMatch(x -> x.gameDir().equals(extra.gameDir()))) {
                found.add(extra);
            }
            fill.run();
        });
        javafx.scene.control.ScrollPane scroll = new javafx.scene.control.ScrollPane(listBox);
        scroll.setFitToWidth(true);
        scroll.setPrefHeight(260);
        VBox box = new VBox(10, status, scroll, Ui.row(8, choose,
                Ui.label("Versions are guessed from the folder. Check the profile before you press Play.",
                        "muted", "small")));
        box.setPrefWidth(560);
        dialog.getDialogPane().setContent(box);
        javafx.scene.control.ButtonType importType =
                new javafx.scene.control.ButtonType("Import", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(javafx.scene.control.ButtonType.CANCEL, importType);
        dialog.setResultConverter(bt -> bt == importType);
        if (!dialog.showAndWait().orElse(false)) {
            return;
        }
        List<Importer.Found> chosen = new ArrayList<>();
        for (int i = 0; i < boxes.size() && i < found.size(); i++) {
            if (boxes.get(i).isSelected()) {
                chosen.add(found.get(i));
            }
        }
        if (chosen.isEmpty()) {
            Ui.notify("Nothing selected to import.");
            return;
        }
        Ui.background("Import from another launcher", () -> {
            List<String> lines = new ArrayList<>();
            for (Importer.Found f : chosen) {
                Profile p = ProfileStore.get().create(f.label(), "vanilla", f.versionId(), f.loader());
                int copied = Importer.copyInto(f, p);
                lines.add(p.name + " (" + copied + " items)");
            }
            return lines;
        }, lines -> {
            refresh();
            app.refreshAll();
            Ui.notify("Imported " + lines.size() + " profile" + (lines.size() == 1 ? "" : "s")
                    + ": " + String.join(", ", lines));
        });
    }

    private void importPack() {
        Path file = Ui.fileChooserOpen(app.stage(), "Import modpack", ".mrpack", ".zip");
        if (file == null) {
            return;
        }
        Ui.background("Importing modpack", () -> {
            var result = io.lumen.launcher.mods.Modpack.importMrpack(file, null,
                    new io.lumen.launcher.download.Progress());
            return result;
        }, result -> {
            app.toast("Imported " + result.profile().name + " (" + result.files() + " files)");
            refresh();
            app.applyBackground();
        });
    }

    private static String initials(String name) {
        return name == null || name.isBlank() ? "?" : name.substring(0, 1).toUpperCase();
    }

    private static String gradientCss(Profile p) {
        var g = Ui.gradient(p.name);
        var stops = g.getStops();
        return "linear-gradient(to bottom right, " + hex(stops.get(0).getColor()) + ", "
                + hex(stops.get(stops.size() - 1).getColor()) + ")";
    }

    private static String hex(javafx.scene.paint.Color c) {
        return String.format("#%02X%02X%02X", (int) (c.getRed() * 255), (int) (c.getGreen() * 255),
                (int) (c.getBlue() * 255));
    }

    static {
        // touch settings so first paint uses the chosen theme
        Settings.get();
        Fs.humanBytes(0);
    }
}
