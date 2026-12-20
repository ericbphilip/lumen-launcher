package io.lumen.launcher.ui;

import io.lumen.launcher.auth.AccountStore;
import io.lumen.launcher.content.Servers;
import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.core.Settings;
import io.lumen.launcher.profiles.ProfileStore;
import io.lumen.launcher.social.DiscordRpc;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.stage.Stage;

import java.awt.Image;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.util.concurrent.atomic.AtomicBoolean;

/** The real launcher shell: window, tray icon, first-run wizard and pending launch. */
public class LauncherApp extends Application {
    private static String pendingProfile;
    private static MainView main;
    private static Stage stage;
    private static TrayIcon tray;
    private static final AtomicBoolean trayReady = new AtomicBoolean(false);

    public static void startWith(String profileId, String[] args) {
        pendingProfile = profileId;
        Application.launch(LauncherApp.class, args);
    }

    @Override
    public void start(Stage stage) {
        LauncherApp.stage = stage;
        ThemeManager.init();
        main = new MainView(stage);
        Ui.CURRENT = main;
        stage.show();

        setupTray();
        MusicPlayer.get().init();

        // Warm the version list early, so version menus are full on the first visit.
        Ui.background("version list", () -> {
            if (io.lumen.launcher.core.Net.isOnline()) {
                try {
                    io.lumen.launcher.versions.VersionService.refresh();
                } catch (Exception ignored) {
                }
            }
            return null;
        }, null);

        if (pendingProfile != null && !pendingProfile.isBlank()) {
            ProfileStore store = ProfileStore.get();
            var profile = store.byId(pendingProfile);
            if (profile != null) {
                store.selectedId = profile.id;
                store.save();
                Platform.runLater(() -> main.launch(profile, null));
            }
        }

        Settings settings = Settings.get();
        if (settings.firstRun) {
            Platform.runLater(() -> Wizard.show(main, () -> {
                settings.firstRun = false;
                settings.save();
                main.refreshAll();
            }));
        }
    }

    @Override
    public void stop() {
        shutdown();
    }

    public static boolean trayAvailable() {
        return trayReady.get();
    }

    /** Rebuild the tray menu with the current profiles and state. */
    public static void updateTray() {
        if (!trayReady.get() || tray == null) {
            return;
        }
        try {
            PopupMenu menu = new PopupMenu();
            MenuItem show = new MenuItem("Show Lumen");
            show.addActionListener(e -> Platform.runLater(() -> {
                stage.show();
                stage.toFront();
            }));
            menu.add(show);
            MenuItem play = new MenuItem("Play last profile");
            play.addActionListener(e -> Platform.runLater(() -> {
                stage.show();
                main.launchSelected();
            }));
            menu.add(play);
            menu.addSeparator();
            MenuItem quit = new MenuItem("Quit");
            quit.addActionListener(e -> Platform.runLater(() -> {
                shutdown();
                Platform.exit();
            }));
            menu.add(quit);
            tray.setPopupMenu(menu);
            ProfileStore store = ProfileStore.get();
            var selected = store.selected();
            if (selected != null) {
                tray.setToolTip("Lumen Launcher · " + selected.name);
            }
        } catch (Exception e) {
            Logs.get().debug("Tray update failed: {}", e.toString());
        }
    }

    private static void setupTray() {
        Settings settings = Settings.get();
        if (!settings.trayEnabled || !SystemTray.isSupported()) {
            return;
        }
        try {
            Image logo = AppIcon.awtImage();
            if (logo == null) {
                Logs.get().warn("Tray icon unavailable: logo image is missing");
                return;
            }
            SystemTray systemTray = SystemTray.getSystemTray();
            tray = new TrayIcon(logo, "Lumen Launcher", new PopupMenu());
            tray.setImageAutoSize(true);
            tray.addActionListener(e -> Platform.runLater(() -> {
                if (stage.isShowing()) {
                    stage.hide();
                } else {
                    stage.show();
                    stage.toFront();
                }
            }));
            systemTray.add(tray);
            trayReady.set(true);
            updateTray();
        } catch (Exception e) {
            Logs.get().warn("Tray icon unavailable: {}", e.toString());
        }
    }

    /** Save everything and remove the tray icon. Safe to call more than once. */
    public static void shutdown() {
        try {
            Settings.get().save();
            ProfileStore.get().save();
            AccountStore.get().save();
            Servers.get().save();
        } catch (Exception e) {
            Logs.get().debug("Shutdown save failed: {}", e.toString());
        }
        try {
            DiscordRpc.get().close();
        } catch (Exception ignored) {
        }
        try {
            if (tray != null && SystemTray.isSupported()) {
                SystemTray.getSystemTray().remove(tray);
                tray = null;
                trayReady.set(false);
            }
        } catch (Exception ignored) {
        }
        try {
            MusicPlayer.get().stop();
        } catch (Exception ignored) {
        }
        Logs.get().info("Lumen Launcher stopped. Data folder: {}", Dirs.root());
    }
}
