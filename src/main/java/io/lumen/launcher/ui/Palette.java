package io.lumen.launcher.ui;

import io.lumen.launcher.core.Settings;
import io.lumen.launcher.profiles.ProfileStore;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.util.ArrayList;
import java.util.List;

/** Small command palette (Ctrl+K) and a shared form dialog. */
public final class Palette {
    private static Stage open;

    private Palette() {
    }

    private record Command(String name, Runnable action) {
    }

    public static void show(MainView app) {
        if (open != null && open.isShowing()) {
            open.toFront();
            return;
        }
        List<Command> commands = new ArrayList<>();
        commands.add(new Command("Home", () -> app.showPage("home")));
        commands.add(new Command("Profiles", () -> app.showPage("profiles")));
        commands.add(new Command("Versions", () -> app.showPage("versions")));
        commands.add(new Command("Mods", () -> app.showPage("mods")));
        commands.add(new Command("Worlds", () -> app.showPage("worlds")));
        commands.add(new Command("Screenshots", () -> app.showPage("screenshots")));
        commands.add(new Command("Servers", () -> app.showPage("servers")));
        commands.add(new Command("Music", () -> app.showPage("music")));
        commands.add(new Command("Accounts", () -> app.showPage("accounts")));
        commands.add(new Command("Stats", () -> app.showPage("stats")));
        commands.add(new Command("Settings", () -> app.showPage("settings")));
        commands.add(new Command("Play selected profile", () -> app.launchSelected()));
        commands.add(new Command("Refresh everything", app::refreshAll));
        commands.add(new Command("Open game folder", () -> {
            var profile = ProfileStore.get().selected();
            if (profile != null) {
                profile.ensureFolders();
                Ui.open(profile.gameDir());
            }
        }));
        commands.add(new Command("Open launcher data folder", () -> Ui.open(io.lumen.launcher.core.Dirs.root())));
        commands.add(new Command("Toggle music", () -> {
            MusicPlayer.get().toggle();
            Ui.toast("Music " + (MusicPlayer.get().isPlaying() ? "playing" : "paused"));
        }));
        commands.add(new Command("Quit launcher", () -> {
            LauncherApp.shutdown();
            javafx.application.Platform.exit();
        }));

        TextField input = Ui.field("Type a command…", "");
        VBox results = new VBox(2);
        results.setPadding(new Insets(4));
        Label hint = Ui.label("Enter runs the first match. Esc closes.", "muted", "tiny");

        Stage stage = new Stage(StageStyle.TRANSPARENT);
        stage.initOwner(app.stage());
        stage.setAlwaysOnTop(true);
        VBox root = new VBox(8, input, results, hint);
        root.getStyleClass().addAll("root", "card");
        root.setPadding(new Insets(14));
        root.setStyle("-fx-background-color: rgba(18,18,26,0.97); -fx-background-radius: 14px;");
        Scene scene = new Scene(root, 560, 380);
        scene.setFill(javafx.scene.paint.Color.TRANSPARENT);
        Ui.style(scene);
        stage.setScene(scene);
        open = stage;

        Runnable rerender = () -> {
            results.getChildren().clear();
            String query = input.getText() == null ? "" : input.getText().toLowerCase().trim();
            for (Command command : commands) {
                if (!query.isEmpty() && !command.name().toLowerCase().contains(query)) {
                    continue;
                }
                Button button = new Button(command.name());
                button.setMaxWidth(Double.MAX_VALUE);
                button.setAlignment(Pos.CENTER_LEFT);
                button.setOnAction(e -> {
                    stage.close();
                    command.action().run();
                });
                results.getChildren().add(button);
            }
            if (results.getChildren().isEmpty()) {
                results.getChildren().add(Ui.label("No command matches.", "muted", "small"));
            }
        };
        input.textProperty().addListener((o, a, b) -> rerender.run());
        input.setOnAction(e -> {
            if (!results.getChildren().isEmpty()
                    && results.getChildren().get(0) instanceof Button first) {
                first.fire();
            }
        });
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                stage.close();
            }
        });
        rerender.run();
        stage.setOnShown(e -> input.requestFocus());
        stage.setOnHidden(e -> open = null);
        stage.setX(app.stage().getX() + (app.stage().getWidth() - 560) / 2);
        stage.setY(app.stage().getY() + 120);
        stage.show();
    }

    /** Shared OK/Cancel dialog. Returns true when the user presses OK. */
    public static boolean form(MainView app, String title, Node content) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle(title);
        dialog.setHeaderText(title);
        dialog.initOwner(app.stage());
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().setPrefWidth(520);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
        return dialog.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }
}
