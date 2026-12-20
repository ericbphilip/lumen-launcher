package io.lumen.launcher.ui;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Settings;
import io.lumen.launcher.java.JavaManager;
import io.lumen.launcher.profiles.ProfileStore;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.util.Random;

/** Hidden developer panel. Client side only. Password protected. */
public final class AdminPanel {
    private AdminPanel() {
    }

    public static void show(MainView app) {
        PasswordField password = new PasswordField();
        password.setPromptText("Admin password");
        VBox prompt = new VBox(10, Ui.label("Hidden panel", "subtitle"),
                Ui.label("This panel is for the launcher developer. Default password: lumen-dev",
                        "muted", "small"),
                password);
        Dialog<javafx.scene.control.ButtonType> ask = new Dialog<>();
        ask.setTitle("Hidden panel");
        ask.initOwner(app.stage());
        ask.getDialogPane().setContent(prompt);
        ask.getDialogPane().getButtonTypes().addAll(javafx.scene.control.ButtonType.CANCEL,
                javafx.scene.control.ButtonType.OK);
        var answer = ask.showAndWait();
        if (answer.isEmpty() || answer.get() != javafx.scene.control.ButtonType.OK) {
            return;
        }
        if (!Settings.get().checkAdminPassword(password.getText())) {
            Ui.error("Wrong password", "The admin password is not correct.");
            return;
        }
        openPanel(app);
    }

    /** Opens the panel without the password step. Used by the UI test. */
    static void openPanel(MainView app) {
        Stage stage = new Stage();
        stage.initOwner(app.stage());
        stage.setTitle("Lumen hidden panel");
        Settings s = Settings.get();

        CheckBox devMode = new CheckBox("Developer mode");
        devMode.setSelected(s.devMode);
        devMode.setOnAction(e -> {
            s.devMode = devMode.isSelected();
            s.save();
            Ui.toast("Developer mode " + (s.devMode ? "on" : "off"));
        });
        CheckBox debugLog = new CheckBox("Show debug hints in the UI");
        debugLog.setSelected(s.devMode);

        Label stats = Ui.label("Profiles: " + ProfileStore.get().profiles.size()
                + "  ·  Data: " + Dirs.root(), "muted", "small");
        TextArea diagnostics = new TextArea(JavaManager.diagnostics());
        diagnostics.setEditable(false);
        diagnostics.setPrefRowCount(10);

        Button openData = Ui.button("Open data folder", null, () -> Ui.open(Dirs.root()));
        Button openLogs = Ui.button("Open logs", null, () -> Ui.open(Dirs.logs()));
        Button reloadTheme = Ui.button("Reload CSS", null, () -> {
            ThemeManager.reload();
            Ui.toast("Theme reloaded.");
        });
        Button resetPassword = Ui.button("Reset admin password", null, () -> {
            s.adminPasswordHash = "";
            s.save();
            Ui.toast("Password reset to lumen-dev");
        });

        Label fun = Ui.label("Silly little sandbox", "subtitle");
        Pane sandbox = new Pane();
        sandbox.setPrefSize(520, 220);
        sandbox.setStyle("-fx-background-color: #0E0E14; -fx-background-radius: 12px;");
        Canvas canvas = new Canvas(520, 220);
        sandbox.getChildren().add(canvas);
        Random random = new Random();
        Button confetti = Ui.button("Make confetti", null, () -> {
            GraphicsContext g = canvas.getGraphicsContext2D();
            Timeline timeline = new Timeline();
            for (int frame = 0; frame < 90; frame++) {
                final int f = frame;
                timeline.getKeyFrames().add(new KeyFrame(Duration.millis(30 * f), e -> {
                    g.clearRect(0, 0, 520, 220);
                    for (int i = 0; i < 80; i++) {
                        double x = (random.nextDouble() * 520 + f * (random.nextDouble() * 3 - 1.5)) % 520;
                        double y = (random.nextDouble() * 40 + f * 2.6) % 220;
                        g.setFill(Color.hsb(random.nextDouble() * 360, 0.8, 1.0));
                        g.fillRect(x, y, 6, 9);
                    }
                }));
            }
            timeline.play();
        });

        VBox left = new VBox(12, Ui.label("ADMIN", "h1"), stats, devMode, debugLog,
                new javafx.scene.control.Separator(),
                Ui.label("Diagnostics", "subtitle"), diagnostics,
                Ui.row(8, openData, openLogs, reloadTheme, resetPassword),
                new javafx.scene.control.Separator(),
                fun, sandbox, Ui.row(8, confetti),
                Ui.label("Nothing here talks to a server. It only changes your local launcher.",
                        "muted", "small"));
        left.setPadding(new Insets(18));
        left.setPrefWidth(560);

        // A ScrollPane root has no background of its own, so put it on a solid panel.
        javafx.scene.layout.StackPane root = new javafx.scene.layout.StackPane(Ui.scroll(left));
        root.getStyleClass().add("root");
        Scene scene = new Scene(root, 620, 700);
        Ui.style(scene);
        stage.setScene(scene);
        stage.show();
    }
}
