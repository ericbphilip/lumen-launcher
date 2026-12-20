package io.lumen.launcher.ui;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Settings;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Opens every page and the dialogs on a real JavaFX window. Fails on any exception. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class UiSmokeTest {
    private static Stage stage;
    private static MainView app;
    private final List<String> failures = new ArrayList<>();

    @BeforeAll
    void setup() throws Exception {
        Path data = Files.createTempDirectory("lumen-ui-test");
        Dirs.init(data, false);
        Settings.get().firstRun = false;
        Settings.get().animations = false;
        Settings.get().trayEnabled = false;
        Settings.get().save();
        startToolkit();
        runFx(() -> {
            ThemeManager.init();
            stage = new Stage();
            app = new MainView(stage);
            Ui.CURRENT = app;
            stage.show();
        });
    }

    @AfterAll
    void tearDown() throws Exception {
        runFx(() -> {
            if (stage != null) {
                stage.close();
            }
        });
        Platform.exit();
    }

    @Test
    void everyPageOpens() {
        List<String> ids = List.of("home", "profiles", "versions", "mods", "worlds", "screenshots",
                "servers", "music", "accounts", "stats", "settings");
        for (String id : ids) {
            try {
                String title = Character.toUpperCase(id.charAt(0)) + id.substring(1);
                boolean switched = false;
                for (int attempt = 0; attempt < 4 && !switched; attempt++) {
                    runFx(() -> {
                        Button nav = findNav(title);
                        if (nav == null) {
                            throw new IllegalStateException("No nav button for " + title);
                        }
                        nav.fire();
                    });
                    Thread.sleep(400 + attempt * 200L);
                    switched = pageIs(id);
                }
                if (!switched) {
                    failures.add(id + ": did not become the active page (current "
                            + activePage() + ")");
                }
                runFx(() -> {
                    if (findText(app, "This page failed to load.") != null) {
                        failures.add(id + ": page failed to load");
                    }
                    snapshot(id);
                });
            } catch (Throwable t) {
                failures.add(id + ": " + t);
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void appIconIsSet() {
        try {
            runFx(() -> {
                if (stage.getIcons().isEmpty()) {
                    failures.add("icon: the window has no icon");
                }
                if (AppIcon.images().size() < 5) {
                    failures.add("icon: only " + AppIcon.images().size() + " sizes loaded");
                }
                if (AppIcon.awtImage() == null) {
                    failures.add("icon: no tray image");
                }
            });
        } catch (Throwable t) {
            failures.add("icon: " + t);
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void versionOptionsAreNeverEmpty() {
        java.util.List<String> options = io.lumen.launcher.versions.VersionService.releaseOptions(60);
        assertTrue(options.size() >= 10, "Only " + options.size() + " version options");
        assertTrue(options.contains("1.20.1"), "Fallback 1.20.1 is missing");
    }

    @Test
    void paletteOpens() {
        try {
            runFx(() -> Palette.show(app));
            Thread.sleep(800);
            int open = windowCount();
            if (open <= 0) {
                failures.add("palette: no window opened");
            }
            closeExtraWindows();
        } catch (Throwable t) {
            failures.add("palette: " + t);
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void wizardOpens() {
        try {
            startDialogCloser();
            runFx(() -> Wizard.show(app, null));
            Thread.sleep(500);
            closeExtraWindows();
        } catch (Throwable t) {
            failures.add("wizard: " + t);
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void adminPanelOpens() {
        try {
            closeExtraWindows();
            runFx(() -> AdminPanel.openPanel(app));
            boolean saved = false;
            for (int attempt = 0; attempt < 8 && !saved; attempt++) {
                Thread.sleep(500);
                saved = Boolean.TRUE.equals(snapshotAdminPanel());
            }
            if (!saved) {
                failures.add("admin panel: the hidden panel window did not appear (windows: "
                        + windowTitles() + ")");
            }
            closeExtraWindows();
        } catch (Throwable t) {
            failures.add("admin panel: " + t);
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void versionRenameIsShown() {
        try {
            runFx(() -> {
                Settings.get().versionNames.put("26.4", "My Custom 26.4");
                findNav("Versions").fire();
                // Another test may have left the page on a different filter.
                if (app.currentPage() instanceof Parent page) {
                    Button releases = findButton(page, "Releases");
                    if (releases != null) {
                        releases.fire();
                    }
                }
            });
            Thread.sleep(900);
            runFx(() -> {
                if (findText(app, "My Custom 26.4") == null) {
                    failures.add("versions: custom name is not shown");
                }
                snapshot("versions-renamed");
                Settings.get().versionNames.remove("26.4");
            });
        } catch (Throwable t) {
            failures.add("rename: " + t);
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void crashDialogTextIsReadable() {
        try {
            Platform.runLater(() -> {
                javafx.scene.control.TextArea area = new javafx.scene.control.TextArea(
                        "A library or mod does not match.\n\nThe game loaded a file that expects a different "
                                + "Minecraft or loader version.\n\nSuggestions:\n- Check that all mods are for this "
                                + "exact Minecraft version.\n- Run Verify files to repair libraries.\n\nEvidence:\n"
                                + "Caused by: java.lang.ClassNotFoundException: example.loader.KnotClient");
                area.setEditable(false);
                area.setWrapText(true);
                area.setPrefHeight(320);
                javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                        javafx.scene.control.Alert.AlertType.ERROR);
                alert.initOwner(stage);
                alert.setTitle("Minecraft stopped");
                alert.setHeaderText("A library or mod does not match.");
                alert.getDialogPane().setContent(area);
                alert.getDialogPane().setPrefWidth(640);
                alert.showAndWait();
            });
            Thread.sleep(1400);
            runFx(() -> {
                for (Window w : others()) {
                    if (w instanceof Stage dialog && dialog.getIcons().isEmpty()) {
                        failures.add("dialog: window has no icon");
                    }
                    if (w.getScene() != null) {
                        saveImage(w.getScene().getRoot(), "dialog-crash");
                    }
                }
                for (Window w : others()) {
                    w.hide();
                }
            });
            // Let the modal dialog finish before the next test opens its own windows.
            for (int i = 0; i < 10 && windowCount() > 0; i++) {
                Thread.sleep(200);
            }
        } catch (Throwable t) {
            failures.add("crash dialog: " + t);
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void crashHelperShowsReasonAndFixButton() {
        try {
            closeExtraWindows();
            io.lumen.launcher.profiles.Profile profile = io.lumen.launcher.profiles.ProfileStore.get()
                    .ensureDefault();
            io.lumen.launcher.launch.CrashAnalyzer.CrashReport report =
                    io.lumen.launcher.launch.CrashAnalyzer.analyze(
                            "java.lang.OutOfMemoryError: Java heap space", 1);
            Thread closer = new Thread(() -> {
                for (int i = 0; i < 12; i++) {
                    sleep(250);
                    Platform.runLater(() -> {
                        for (Window w : others()) {
                            Parent root = w.getScene() == null ? null : w.getScene().getRoot();
                            if (root == null) {
                                continue;
                            }
                            if (findButton(root, "Fix it") == null) {
                                failures.add("crash helper: no Fix it button (window: "
                                        + (w instanceof Stage s ? s.getTitle() : "?") + ")");
                            }
                            if (findText(root, "The game ran out of memory.") == null) {
                                failures.add("crash helper: reason is not shown");
                            }
                            Button close = findButton(root, "Close");
                            if (close != null) {
                                close.fire();
                            }
                        }
                    });
                }
            }, "crash-helper-closer");
            closer.setDaemon(true);
            closer.start();
            runFx(() -> app.showCrash(report, profile));
            closer.interrupt();
            closeExtraWindows();
        } catch (Throwable t) {
            failures.add("crash helper: " + t);
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    /** Clicks every button on every page. Dialogs are closed with Cancel/Close. */
    @Test
    void everyButtonIsClickable() {
        List<String> errors = new java.util.concurrent.CopyOnWriteArrayList<>();
        List<String> skipped = new ArrayList<>();
        List<String> dialogs = new java.util.concurrent.CopyOnWriteArrayList<>();
        Ui.testPicker = title -> null;
        Ui.testOpener = path -> {
        };
        Thread.UncaughtExceptionHandler oldHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            errors.add(thread.getName() + ": " + error);
            error.printStackTrace();
        });
        Thread closer = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                Platform.runLater(() -> {
                    for (Window w : others()) {
                        String title = w instanceof Stage s && s.getTitle() != null ? s.getTitle() : "";
                        if (!title.isEmpty() && !dialogs.contains(title)) {
                            dialogs.add(title);
                        }
                        dismiss(w);
                    }
                });
                sleep(120);
            }
        }, "button-closer");
        closer.setDaemon(true);
        int fired = 0;
        try {
            closer.start();
            List<String> ids = List.of("home", "profiles", "versions", "mods", "worlds", "screenshots",
                    "servers", "music", "accounts", "stats", "settings");
            for (String id : ids) {
                openPage(id);
                List<Button> buttons = pageButtons();
                if (buttons.isEmpty() && !id.equals("stats")) {
                    errors.add(id + ": no buttons found");
                }
                for (Button b : buttons) {
                    String label = buttonLabel(b);
                    if (skipButton(b)) {
                        skipped.add(id + ": " + label);
                        continue;
                    }
                    try {
                        fireAndWait(b);
                        fired++;
                        if (!id.equals(activePage())) {
                            openPage(id);
                        }
                    } catch (Throwable t) {
                        errors.add(id + ": " + label + ": " + t);
                    }
                }
                closeExtraWindows();
            }
        } catch (Throwable t) {
            errors.add("sweep: " + t);
        } finally {
            closer.interrupt();
            Thread.setDefaultUncaughtExceptionHandler(oldHandler);
            Ui.testPicker = null;
            Ui.testOpener = null;
        }
        for (String title : dialogs) {
            if (unexpectedDialog(title)) {
                errors.add("unexpected dialog: " + title);
            }
        }
        assertTrue(errors.isEmpty(), "Buttons clicked: " + fired + ", skipped: " + skipped
                + "\nDialogs seen: " + dialogs + "\n" + String.join("\n", errors));
        assertTrue(fired >= 35, "Only " + fired + " buttons were clicked");
    }

    private static void openPage(String id) throws Exception {
        String title = Character.toUpperCase(id.charAt(0)) + id.substring(1);
        for (int attempt = 0; attempt < 6; attempt++) {
            runFx(() -> {
                Button nav = findNav(title);
                if (nav != null) {
                    nav.fire();
                }
            });
            if (pageIs(id)) {
                return;
            }
            Thread.sleep(250);
        }
        throw new IllegalStateException("Could not open page " + id);
    }

    private static List<Button> pageButtons() throws Exception {
        List<Button> out = new ArrayList<>();
        runFx(() -> {
            Node page = app.currentPage();
            if (page == null) {
                return;
            }
            for (Node n : page.lookupAll(".button")) {
                if (n instanceof Button b) {
                    out.add(b);
                }
            }
        });
        return out;
    }

    private static String buttonLabel(Button b) {
        String text = b.getText() == null ? "" : b.getText().trim();
        if (!text.isEmpty()) {
            return text;
        }
        return b.getTooltip() == null || b.getTooltip().getText() == null ? "(icon)" : b.getTooltip().getText();
    }

    /** Play buttons would start Minecraft and Install buttons download game files. */
    private static boolean skipButton(Button b) {
        if (b.getGraphic() instanceof org.kordamp.ikonli.javafx.FontIcon icon
                && icon.getIconCode() == org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.PLAY) {
            return true;
        }
        String text = b.getText() == null ? "" : b.getText().trim();
        return text.startsWith("Install") || text.equals("Check updates") || text.equals("RUNNING");
    }

    private static void fireAndWait(Button b) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                b.fire();
            } finally {
                done.countDown();
            }
        });
        if (!done.await(8, TimeUnit.SECONDS)) {
            throw new IllegalStateException("button blocked the window");
        }
        Thread.sleep(120);
    }

    /** Press Cancel or Close on a dialog, or hide a plain window. */
    private static void dismiss(Window w) {
        Parent root = w.getScene() == null ? null : w.getScene().getRoot();
        for (String text : List.of("Cancel", "Close")) {
            Button b = findButton(root, text);
            if (b != null) {
                b.fire();
                return;
            }
        }
        w.hide();
    }

    private static boolean unexpectedDialog(String title) {
        if (title.startsWith("Edit ") || title.endsWith(" failed")) {
            return false;
        }
        return !List.of("Add offline account", "Add server", "New profile", "Rename version",
                "Import from another launcher", "Skin not valid", "Minecraft stopped",
                "Restore a world backup", "Clear playlist", "Delete screenshot", "Delete profile",
                "Delete mod", "Delete world", "Remove account", "Remove server",
                "Microsoft login is not set up", "No path", "Pick a Minecraft version").contains(title);
    }

    // ------------------------------------------------------------------ helpers

    /** Save the window picture for a quick visual review. */
    private static void snapshot(String id) {
        saveImage(app, id);
    }

    private static void saveImage(Node node, String id) {
        if (node == null) {
            return;
        }
        try {
            java.nio.file.Path dir = java.nio.file.Path.of("build", "ui-review");
            java.nio.file.Files.createDirectories(dir);
            javafx.scene.image.WritableImage image = node.snapshot(null, null);
            javax.imageio.ImageIO.write(javafx.embed.swing.SwingFXUtils.fromFXImage(image, null),
                    "png", dir.resolve(id + ".png").toFile());
        } catch (Exception ignored) {
        }
    }

    private static boolean pageIs(String id) throws Exception {
        AtomicReference<Boolean> same = new AtomicReference<>(false);
        runFx(() -> same.set(id.equals(app.activePage())));
        return same.get();
    }

    private static String activePage() throws Exception {
        AtomicReference<String> page = new AtomicReference<>("");
        runFx(() -> page.set(app.activePage()));
        return page.get();
    }

    private static Button findNav(String text) {
        for (Node node : app.lookupAll(".nav-button")) {
            if (node instanceof Button b && text.equals(b.getText())) {
                return b;
            }
        }
        return null;
    }

    private static void startToolkit() throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        Platform.startup(ready::countDown);
        if (!ready.await(20, TimeUnit.SECONDS)) {
            throw new IllegalStateException("JavaFX did not start");
        }
    }

    private static void runFx(Runnable action) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> error = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                error.set(t);
            } finally {
                done.countDown();
            }
        });
        if (!done.await(30, TimeUnit.SECONDS)) {
            throw new IllegalStateException("JavaFX action timed out");
        }
        if (error.get() != null) {
            throw new RuntimeException(error.get());
        }
    }

    private static List<Window> others() {
        List<Window> out = new ArrayList<>();
        for (Window w : Window.getWindows()) {
            if (w != stage && w.isShowing()) {
                out.add(w);
            }
        }
        return out;
    }

    private static int windowCount() throws Exception {
        AtomicInteger count = new AtomicInteger();
        runFx(() -> count.set(others().size()));
        return count.get();
    }

    private static void closeExtraWindows() throws Exception {
        runFx(() -> {
            for (Window w : others()) {
                Button cancel = findButton(w.getScene() == null ? null : w.getScene().getRoot(), "Cancel");
                if (cancel != null) {
                    cancel.fire();
                } else {
                    w.hide();
                }
            }
        });
    }

    /** Closes dialog windows shortly after they open, so showAndWait returns. */
    private static void startDialogCloser() {
        Thread t = new Thread(() -> {
            for (int i = 0; i < 12; i++) {
                sleep(400);
                Platform.runLater(() -> {
                    for (Window w : others()) {
                        Button cancel = findButton(w.getScene() == null ? null : w.getScene().getRoot(), "Cancel");
                        if (cancel != null) {
                            cancel.fire();
                        }
                    }
                });
            }
        }, "dialog-closer");
        t.setDaemon(true);
        t.start();
    }

    private static String windowTitles() throws Exception {
        AtomicReference<String> titles = new AtomicReference<>("");
        runFx(() -> {
            List<String> list = new ArrayList<>();
            for (Window w : Window.getWindows()) {
                list.add(w instanceof Stage s ? s.getTitle() : w.getClass().getSimpleName()
                        + (w.isShowing() ? "" : "(hidden)"));
            }
            titles.set(String.join(" | ", list));
        });
        return titles.get();
    }

    /** Saves a picture of the hidden panel window when it is on screen. */
    private static Boolean snapshotAdminPanel() throws Exception {
        AtomicReference<Boolean> found = new AtomicReference<>(false);
        runFx(() -> {
            for (Window w : others()) {
                if (w instanceof Stage s && s.getTitle() != null && s.getTitle().contains("hidden")) {
                    saveImage(w.getScene() == null ? null : w.getScene().getRoot(), "admin-panel");
                    found.set(true);
                }
            }
        });
        return found.get();
    }

    /** Types the default admin password and presses OK. */
    private static void startAdminDriver() {
        Thread t = new Thread(() -> {
            for (int i = 0; i < 20; i++) {
                sleep(300);
                Platform.runLater(() -> {
                    for (Window w : others()) {
                        Parent root = w.getScene() == null ? null : w.getScene().getRoot();
                        PasswordField field = find(root, PasswordField.class);
                        if (field != null && field.getText().isEmpty()) {
                            field.setText("lumen-dev");
                        }
                        Button ok = findButton(root, "OK");
                        if (ok != null) {
                            ok.fire();
                            return;
                        }
                        if (w instanceof Stage s && "Lumen hidden panel".equals(s.getTitle())) {
                            return;
                        }
                    }
                });
            }
        }, "admin-driver");
        t.setDaemon(true);
        t.start();
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static <T extends Node> T find(Parent root, Class<T> type) {
        if (root == null) {
            return null;
        }
        for (Node node : root.lookupAll("*")) {
            if (type.isInstance(node)) {
                return type.cast(node);
            }
        }
        return null;
    }

    private static Button findButton(Parent root, String text) {
        if (root == null) {
            return null;
        }
        for (Node node : root.lookupAll(".button")) {
            if (node instanceof Button b && text.equals(b.getText())) {
                return b;
            }
        }
        return null;
    }

    private static String findText(Parent root, String text) {
        if (root == null) {
            return null;
        }
        for (Node node : root.lookupAll(".label")) {
            if (node instanceof Label l && text.equals(l.getText())) {
                return text;
            }
        }
        return null;
    }
}
