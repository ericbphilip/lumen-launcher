package io.lumen.launcher.plugins;

import javafx.scene.Node;

import java.nio.file.Path;
import java.util.function.Supplier;

/** Public plugin surface. A plugin is a jar in /plugins with a ServiceLoader entry. */
public interface PluginApi {
    default String name() {
        return getClass().getSimpleName();
    }

    default String version() {
        return "1.0";
    }

    default void onLoad(PluginContext context) {
    }

    default void onLaunch(String profileId, String versionId) {
    }

    default void onExit(String profileId, int exitCode) {
    }

    default void onUnload() {
    }

    /** Context passed to a plugin when it loads. */
    interface PluginContext {
        Path dataFolder();

        Path launcherFolder();

        void log(String message);

        /** Add a CSS theme file that appears in the theme list. */
        void addTheme(String themeName, Path cssFile);

        /** Add an extra sidebar page. The supplier runs on the JavaFX thread. */
        void addPage(String title, Supplier<Node> pageFactory);
    }
}
