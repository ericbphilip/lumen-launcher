package io.lumen.launcher.ui;

import io.lumen.launcher.content.Screenshots;
import io.lumen.launcher.profiles.Profile;
import io.lumen.launcher.profiles.ProfileStore;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.util.List;

/** Grid of game screenshots with Copy and Share buttons and a viewer. */
public class ScreenshotsPage extends VBox implements Refreshable {
    private final MainView app;
    private final ComboBox<Profile> profileBox = new ComboBox<>();
    private final FlowPane grid = new FlowPane(14, 14);

    public ScreenshotsPage(MainView app) {
        super(10);
        this.app = app;
        profileBox.setPrefWidth(220);
        profileBox.setOnAction(e -> {
            Profile p = profileBox.getValue();
            if (p != null) {
                ProfileStore.get().selectedId = p.id;
                ProfileStore.get().save();
                rebuild();
            }
        });
        HBox top = new HBox(10, Ui.label("Profile", "muted", "small"), profileBox, Ui.spacer(),
                Ui.label("Copy puts the picture on your clipboard. Share copies the file to paste in a chat.",
                        "muted", "small"),
                Ui.button("Open folder", FontAwesomeSolid.FOLDER_OPEN, () -> {
                    Profile p = profileBox.getValue();
                    if (p != null) {
                        p.ensureFolders();
                        Ui.open(p.screenshotsDir());
                    }
                }));
        top.setAlignment(Pos.CENTER_LEFT);
        ScrollPane scroll = new ScrollPane(grid);
        scroll.setFitToWidth(true);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        getChildren().addAll(top, scroll);
        refresh();
    }

    @Override
    public void refresh() {
        profileBox.getItems().setAll(ProfileStore.get().profiles);
        Profile p = ProfileStore.get().selected();
        if (p != null) {
            profileBox.getSelectionModel().select(p);
        }
        rebuild();
    }

    private void rebuild() {
        grid.getChildren().clear();
        Profile p = profileBox.getValue();
        if (p == null) {
            return;
        }
        List<Screenshots.Shot> shots = Screenshots.list(p);
        for (Screenshots.Shot shot : shots) {
            grid.getChildren().add(tile(shot));
        }
        if (shots.isEmpty()) {
            grid.getChildren().add(Ui.label("No screenshots yet. Press F2 in game.", "muted"));
        }
    }

    /** One picture in the grid with its own Copy and Share buttons. */
    private VBox tile(Screenshots.Shot shot) {
        StackPane image = new StackPane();
        image.setPrefSize(252, 150);
        image.setMinSize(252, 150);
        image.setMaxSize(252, 150);
        image.getStyleClass().add("card-2");
        image.setStyle("-fx-cursor: hand;");
        try {
            Image img = new Image(shot.file().toUri().toString(), 252, 150, true, true, true);
            ImageView view = new ImageView(img);
            view.setFitWidth(244);
            view.setFitHeight(142);
            view.setPreserveRatio(true);
            image.getChildren().add(view);
        } catch (Exception e) {
            image.getChildren().add(Ui.label(shot.name(), "small"));
        }
        image.setOnMouseClicked(e -> viewer(shot));
        Label name = Ui.label(shot.name(), "muted", "tiny");
        name.setMaxWidth(150);
        Button copy = Ui.button("Copy", FontAwesomeSolid.COPY, () -> copyImage(shot));
        Button share = Ui.button("Share", FontAwesomeSolid.SHARE_ALT, () -> shareFile(shot));
        copy.setTooltip(new javafx.scene.control.Tooltip("Copy the picture so you can paste it anywhere"));
        share.setTooltip(new javafx.scene.control.Tooltip("Copy the file so you can paste it in Discord or a chat"));
        HBox actions = new HBox(6, copy, share, Ui.spacer(), name);
        actions.setAlignment(Pos.CENTER_LEFT);
        VBox tile = new VBox(6, image, actions);
        tile.setPrefWidth(252);
        return tile;
    }

    private void copyImage(Screenshots.Shot shot) {
        try {
            Image img = new Image(shot.file().toUri().toString());
            ClipboardContent content = new ClipboardContent();
            content.putImage(img);
            Clipboard.getSystemClipboard().setContent(content);
            Ui.notify("Screenshot copied. Paste it in Discord, WhatsApp, or a document.");
        } catch (Exception e) {
            Ui.notify("Could not copy this screenshot.");
        }
    }

    private void shareFile(Screenshots.Shot shot) {
        try {
            ClipboardContent content = new ClipboardContent();
            content.putFiles(List.of(shot.file().toFile()));
            Clipboard.getSystemClipboard().setContent(content);
            Ui.notify("Screenshot file copied. Paste it in a chat to send it.");
        } catch (Exception e) {
            Ui.notify("Could not copy this screenshot file.");
        }
    }

    private void viewer(Screenshots.Shot shot) {
        Dialog<javafx.scene.control.ButtonType> dialog = new Dialog<>();
        dialog.setTitle(shot.name());
        dialog.initOwner(app.stage());
        ImageView view = new ImageView();
        try {
            view.setImage(new Image(shot.file().toUri().toString(), 1200, 900, true, true, true));
        } catch (Exception ignored) {
        }
        view.setPreserveRatio(true);
        view.setFitWidth(880);
        VBox box = new VBox(8, view, Ui.label(shot.name() + " · " + io.lumen.launcher.core.Fs.humanBytes(shot.size()),
                "muted", "small"));
        box.setAlignment(Pos.CENTER);
        dialog.getDialogPane().setContent(box);
        javafx.scene.control.ButtonType delete = new javafx.scene.control.ButtonType("Delete");
        javafx.scene.control.ButtonType open = new javafx.scene.control.ButtonType("Open");
        javafx.scene.control.ButtonType copy = new javafx.scene.control.ButtonType("Copy");
        javafx.scene.control.ButtonType share = new javafx.scene.control.ButtonType("Share");
        dialog.getDialogPane().getButtonTypes().addAll(
                javafx.scene.control.ButtonType.CLOSE, open, copy, share, delete);
        dialog.showAndWait().ifPresent(bt -> {
            if (bt == delete) {
                Ui.confirm("Delete screenshot", "Delete " + shot.name() + " forever?", () -> {
                    Screenshots.delete(shot);
                    rebuild();
                });
            } else if (bt == open) {
                Ui.open(shot.file());
            } else if (bt == copy) {
                copyImage(shot);
            } else if (bt == share) {
                shareFile(shot);
            }
        });
    }
}
