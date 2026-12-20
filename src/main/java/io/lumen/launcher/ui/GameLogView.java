package io.lumen.launcher.ui;

import io.lumen.launcher.core.Fs;
import io.lumen.launcher.launch.LaunchService;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.util.concurrent.ConcurrentLinkedQueue;

/** Live game console shown inside the main launcher window. */
public class GameLogView extends VBox {
    private final TextArea console = new TextArea();
    private final Label status = Ui.label("No game running", "muted", "small");
    private final Label size = Ui.label("", "muted", "small");
    private final ConcurrentLinkedQueue<String> queue = new ConcurrentLinkedQueue<>();
    private final Button stop;
    private final Timeline flush;
    private LaunchService.GameSession session;

    public GameLogView() {
        super(10);
        console.setEditable(false);
        console.setWrapText(false);
        console.getStyleClass().add("console");
        console.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(console, Priority.ALWAYS);
        stop = Ui.button("Stop game", FontAwesomeSolid.STOP, () -> {
            LaunchService.GameSession running = LaunchService.active();
            if (running != null) {
                LaunchService.kill(running);
            }
        });
        stop.getStyleClass().add("danger");
        Button copy = Ui.button("Copy", FontAwesomeSolid.COPY, () -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(console.getText());
            Clipboard.getSystemClipboard().setContent(content);
            Ui.toast("Game log copied.");
        });
        Button folder = Ui.button("Logs", FontAwesomeSolid.FOLDER_OPEN, () -> {
            if (session != null && session.logFile != null) {
                Ui.open(session.logFile.getParent());
            }
        });
        HBox bottom = Ui.row(10, stop, copy, folder, Ui.spacer(), status, size);
        bottom.setPadding(new Insets(2, 0, 0, 0));
        getChildren().addAll(console, bottom);
        flush = new Timeline(new KeyFrame(Duration.millis(180), e -> flushOnce()));
        flush.setCycleCount(Timeline.INDEFINITE);
    }

    /** Connect this view to a game session and show its log lines. */
    public void bind(LaunchService.GameSession session) {
        this.session = session;
        while (queue.poll() != null) {
            // Lines logged before bind are already in session.lines.
        }
        console.clear();
        synchronized (session) {
            console.setText(String.join("\n", session.lines));
        }
        if (!console.getText().isEmpty()) {
            console.appendText("\n");
        }
        console.positionCaret(console.getText().length());
        if (session.process.isAlive()) {
            flush.play();
        } else {
            flushOnce();
            flush.stop();
        }
        update();
        if (console.getText().isEmpty()) {
            console.setText("Waiting for Minecraft...\n");
        }
        session.process.onExit().thenRun(() -> Platform.runLater(() -> {
            if (this.session == session) {
                flushOnce();
                flush.stop();
                update();
            }
        }));
    }

    public void append(String line) {
        queue.add(line);
    }

    private void flushOnce() {
        StringBuilder sb = new StringBuilder();
        String line;
        int count = 0;
        while ((line = queue.poll()) != null && count++ < 400) {
            sb.append(line).append('\n');
        }
        if (sb.length() > 0) {
            console.appendText(sb.toString());
        }
        if (console.getText().length() > 400_000) {
            console.deleteText(0, console.getText().length() - 300_000);
        }
        console.positionCaret(console.getText().length());
        update();
    }

    private void update() {
        if (session == null) {
            status.setText("No game running");
            stop.setDisable(true);
            size.setText("");
            return;
        }
        boolean running = session.isRunning();
        if (running) {
            status.setText("Running · " + session.secondsPlayed() + "s");
        } else if (session.exitCode == Integer.MIN_VALUE) {
            status.setText("Stopped");
        } else {
            status.setText("Stopped (" + session.exitCode + ")");
        }
        stop.setDisable(!running);
        size.setText(Fs.humanBytes(session.logFile.toFile().length()) + " log");
    }
}
