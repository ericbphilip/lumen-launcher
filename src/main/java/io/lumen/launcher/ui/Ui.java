package io.lumen.launcher.ui;

import io.lumen.launcher.core.Logs;
import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.kordamp.ikonli.javafx.FontIcon;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Shared UI building blocks. */
public final class Ui {
    public static MainView CURRENT;

    private Ui() {
    }

    public static Label label(String text, String... classes) {
        Label l = new Label(text);
        l.getStyleClass().addAll(classes);
        return l;
    }

    public static FontIcon icon(FontAwesomeSolid icon, double size) {
        FontIcon view = new FontIcon(icon);
        view.setIconSize((int) Math.round(size));
        return view;
    }

    public static Button button(String text, FontAwesomeSolid icon, Runnable action) {
        Button b = new Button(text);
        if (icon != null) {
            b.setGraphic(icon(icon, 13));
        }
        b.setOnAction(e -> action.run());
        return b;
    }

    public static Button iconButton(FontAwesomeSolid icon, String tooltip, Runnable action) {
        Button b = new Button();
        b.setGraphic(icon(icon, 14));
        b.getStyleClass().add("ghost");
        if (tooltip != null) {
            b.setTooltip(new Tooltip(tooltip));
        }
        b.setOnAction(e -> action.run());
        return b;
    }

    public static HBox row(double spacing, Node... children) {
        HBox box = new HBox(spacing, children);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    public static VBox column(double spacing, Node... children) {
        return new VBox(spacing, children);
    }

    public static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    public static Region vspacer() {
        Region r = new Region();
        VBox.setVgrow(r, Priority.ALWAYS);
        return r;
    }

    public static VBox card(Node... children) {
        VBox box = new VBox(10, children);
        box.getStyleClass().add("card");
        return box;
    }

    public static ScrollPane scroll(Node content) {
        ScrollPane pane = new ScrollPane(content);
        pane.setFitToWidth(true);
        pane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        pane.getStyleClass().add("edge-to-edge");
        return pane;
    }

    public static ImageView image(Path path, double width, double height) {
        ImageView view = new ImageView();
        view.setFitWidth(width);
        view.setFitHeight(height);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        try {
            if (path != null && Files.exists(path)) {
                view.setImage(new Image(path.toUri().toString(), width * 2, height * 2, true, true, true));
            }
        } catch (Exception ignored) {
        }
        return view;
    }

    public static void round(Node node, double radius) {
        Rectangle clip = new Rectangle();
        clip.setArcWidth(radius * 2);
        clip.setArcHeight(radius * 2);
        clip.widthProperty().bind(node.layoutBoundsProperty().map(b -> b.getWidth()));
        clip.heightProperty().bind(node.layoutBoundsProperty().map(b -> b.getHeight()));
        node.setClip(clip);
    }

    public static LinearGradient gradient(String seed) {
        String[] palettes = {
                "#6C5CE7", "#00B894", "#0984E3", "#E17055", "#E84393", "#00CEC9", "#FDCB6E", "#A29BFE"};
        int hash = seed == null ? 0 : Math.abs(seed.hashCode());
        Color a = Color.web(palettes[hash % palettes.length]);
        Color b = Color.web(palettes[(hash / 3 + 1) % palettes.length]);
        return new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, a), new Stop(1, b.deriveColor(0, 1, 0.6, 1)));
    }

    public static void toast(String message) {
        if (CURRENT == null) {
            return;
        }
        Platform.runLater(() -> CURRENT.toast(message));
    }

    public static void error(String title, String message) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle(title);
            alert.setHeaderText(title);
            alert.setContentText(message == null ? "" : message);
            if (CURRENT != null) {
                alert.initOwner(CURRENT.stage());
            }
            alert.showAndWait();
        });
    }

    public static void confirm(String title, String message, Runnable onYes) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.getButtonTypes().setAll(ButtonType.CANCEL, ButtonType.OK);
        if (CURRENT != null) {
            alert.initOwner(CURRENT.stage());
        }
        alert.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.OK) {
                onYes.run();
            }
        });
    }

    public static Optional<String> prompt(String title, String header, String initial) {
        TextInputDialog dialog = new TextInputDialog(initial);
        dialog.setTitle(title);
        dialog.setHeaderText(header);
        if (CURRENT != null) {
            dialog.initOwner(CURRENT.stage());
        }
        return dialog.showAndWait();
    }

    /** Test hook: answers file and folder pickers by dialog title. Null shows the real picker. */
    static java.util.function.Function<String, List<Path>> testPicker;
    /** Test hook: receives paths instead of opening them with the operating system. */
    static Consumer<Path> testOpener;
    /** Test hook: receives messages instead of showing a toast. */
    static Consumer<String> testToast;

    public static void notify(String message) {
        if (testToast != null) {
            testToast.accept(message);
            return;
        }
        toast(message);
    }

    public static void open(Path path) {
        if (testOpener != null) {
            testOpener.accept(path);
            return;
        }
        try {
            java.awt.Desktop.getDesktop().open(path.toFile());
        } catch (Exception e) {
            Logs.get().warn("Cannot open {}: {}", path, e.toString());
            toast("Cannot open: " + path);
        }
    }

    /** Run slow work off the UI thread; errors become a dialog. */
    public static <T> void background(String name, Callable<T> work, Consumer<T> done) {
        background(name, work, done, null);
    }

    /** Same as above, but the caller can clean up its own labels when the work fails. */
    public static <T> void background(String name, Callable<T> work, Consumer<T> done,
                                     Consumer<Throwable> onError) {
        Thread t = new Thread(() -> {
            try {
                T result = work.call();
                if (done != null) {
                    Platform.runLater(() -> done.accept(result));
                }
            } catch (Throwable e) {
                Logs.get().warn("Task {} failed: {}", name, e.toString());
                Platform.runLater(() -> {
                    if (onError != null) {
                        onError.accept(e);
                    } else {
                        error(name + " failed", friendly(e));
                    }
                });
            }
        }, name);
        t.setDaemon(true);
        t.start();
    }

    public static void background(String name, Runnable work) {
        background(name, () -> {
            work.run();
            return null;
        }, null);
    }

    public static String friendly(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getMessage() == null) {
            t = t.getCause();
        }
        String msg = t.getMessage();
        if (msg == null || msg.isBlank()) {
            msg = t.getClass().getSimpleName();
        }
        return msg;
    }

    public static FileChooser chooseFile(String title, String... extensions) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        if (extensions.length > 0) {
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                    String.join(", ", extensions), java.util.Arrays.stream(extensions)
                    .map(e -> "*" + e).toArray(String[]::new)));
        }
        return chooser;
    }

    public static void animateIn(Node node) {
        if (!io.lumen.launcher.core.Settings.get().animations) {
            return;
        }
        node.setOpacity(0);
        node.setTranslateY(8);
        FadeTransition fade = new FadeTransition(Duration.millis(180), node);
        fade.setFromValue(0);
        fade.setToValue(1);
        fade.play();
        javafx.animation.TranslateTransition move = new javafx.animation.TranslateTransition(
                Duration.millis(180), node);
        move.setFromY(8);
        move.setToY(0);
        move.play();
    }

    public static Path fileChooserOpen(Stage stage, String title, String... ext) {
        if (testPicker != null) {
            List<Path> picked = testPicker.apply(title);
            return picked == null || picked.isEmpty() ? null : picked.get(0);
        }
        FileChooser chooser = chooseFile(title, ext);
        File file = chooser.showOpenDialog(stage);
        return file == null ? null : file.toPath();
    }

    public static List<Path> filesChooserOpen(Stage stage, String title, String... ext) {
        if (testPicker != null) {
            List<Path> picked = testPicker.apply(title);
            return picked == null ? List.of() : picked;
        }
        FileChooser chooser = chooseFile(title, ext);
        List<File> files = chooser.showOpenMultipleDialog(stage);
        return files == null ? List.of() : files.stream().map(File::toPath).toList();
    }

    public static Path saveChooserOpen(Stage stage, String title, String initialName, String... ext) {
        if (testPicker != null) {
            List<Path> picked = testPicker.apply(title);
            return picked == null || picked.isEmpty() ? null : picked.get(0);
        }
        FileChooser chooser = chooseFile(title, ext);
        chooser.setInitialFileName(initialName);
        File file = chooser.showSaveDialog(stage);
        return file == null ? null : file.toPath();
    }

    public static Path folderChooserOpen(Stage stage, String title) {
        if (testPicker != null) {
            List<Path> picked = testPicker.apply(title);
            return picked == null || picked.isEmpty() ? null : picked.get(0);
        }
        javafx.stage.DirectoryChooser chooser = new javafx.stage.DirectoryChooser();
        chooser.setTitle(title);
        File folder = chooser.showDialog(stage);
        return folder == null ? null : folder.toPath();
    }

    public static List<String> splitList(String text) {
        return text == null ? List.of() : List.of(text.split("\\R"));
    }

    public static void style(Scene scene) {
        ThemeManager.apply(scene, ThemeManager.currentTheme(), io.lumen.launcher.core.Settings.get().accent);
    }

    public static void setMargin(Node node, double top, double right, double bottom, double left) {
        StackPane.setMargin(node, new Insets(top, right, bottom, left));
    }

    public static StackPane stack(Node... nodes) {
        StackPane pane = new StackPane(nodes);
        pane.setAlignment(Pos.TOP_LEFT);
        return pane;
    }

    public static TextField field(String prompt, String text) {
        TextField f = new TextField(text);
        f.setPromptText(prompt);
        return f;
    }
}
