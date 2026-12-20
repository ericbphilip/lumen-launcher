package io.lumen.launcher;

import io.lumen.launcher.auth.OfflineAuth;
import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Json;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.core.Settings;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;

import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Headless-ish self check: verifies core logic and that JavaFX + CSS load. Exit code 0 means OK. */
public final class Smoke {
    private Smoke() {
    }

    public static int run() {
        check("data folder exists", Files.isDirectory(Dirs.root()));
        check("settings roundtrip", settingsRoundtrip());
        check("offline uuid", OfflineAuth.offlineUuid("Steve").equals(OfflineAuth.offlineUuid("Steve"))
                && OfflineAuth.offlineUuid("Steve").version() == 3);
        check("json", Json.GSON != null);
        check("java 21+", Runtime.version().feature() >= 21);
        check("ui toolkit", uiWorks());
        Logs.get().info("Smoke failures: {}", FAILS.get());
        return FAILS.get() == 0 ? 0 : 1;
    }

    private static boolean settingsRoundtrip() {
        try {
            Settings s = Settings.get();
            String old = s.theme;
            s.theme = "smoke-test";
            s.save();
            Settings loaded = Json.read(Dirs.settings(), Settings.class);
            s.theme = old;
            s.save();
            return loaded != null && "smoke-test".equals(loaded.theme);
        } catch (Exception e) {
            Logs.get().error("Settings roundtrip failed", e);
            return false;
        }
    }

    private static boolean uiWorks() {
        CountDownLatch latch = new CountDownLatch(1);
        boolean[] ok = {false};
        try {
            Platform.startup(() -> {
                try {
                    Label label = new Label("Lumen");
                    label.getStyleClass().add("title");
                    Scene scene = new Scene(new StackPane(label), 640, 400);
                    var css = Smoke.class.getResource("/css/base.css");
                    if (css != null) {
                        scene.getStylesheets().add(css.toExternalForm());
                    }
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();
                    ok[0] = css != null;
                } catch (Throwable t) {
                    Logs.get().error("UI smoke failed", t);
                } finally {
                    latch.countDown();
                }
            });
            if (!latch.await(30, TimeUnit.SECONDS)) {
                return false;
            }
            Platform.exit();
            return ok[0];
        } catch (Throwable t) {
            Logs.get().error("JavaFX did not start", t);
            return false;
        }
    }

    private static void check(String name, boolean condition) {
        System.out.println((condition ? "[OK]   " : "[FAIL] ") + name);
        if (!condition) {
            FAILS.incrementAndGet();
        }
    }

    private static final AtomicInteger FAILS = new AtomicInteger();
}
