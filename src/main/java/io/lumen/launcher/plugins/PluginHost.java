package io.lumen.launcher.plugins;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Logs;
import javafx.scene.Node;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.function.Supplier;

/** Loads plugin jars from the plugins folder with an isolated class loader. */
public final class PluginHost {
    public record LoadedPlugin(PluginApi plugin, String name, String version, Path jar) {
    }

    public record ThemeEntry(String name, Path css) {
    }

    public record PageEntry(String title, Supplier<Node> factory) {
    }

    public static final List<LoadedPlugin> LOADED = new ArrayList<>();
    public static final Map<String, Path> THEMES = new LinkedHashMap<>();
    public static final Map<String, Supplier<Node>> PAGES = new LinkedHashMap<>();
    public static final List<String> ERRORS = new ArrayList<>();
    private static boolean loaded;

    private PluginHost() {
    }

    public static synchronized void loadAll() {
        if (loaded) {
            return;
        }
        loaded = true;
        try {
            Files.createDirectories(Dirs.pluginDir());
        } catch (IOException e) {
            ERRORS.add("Cannot create plugins folder: " + e.getMessage());
            return;
        }
        List<Path> jars = new ArrayList<>();
        try (var list = Files.list(Dirs.pluginDir())) {
            list.filter(p -> p.getFileName().toString().endsWith(".jar")).forEach(jars::add);
        } catch (IOException e) {
            ERRORS.add("Cannot list plugins: " + e.getMessage());
            return;
        }
        for (Path jar : jars) {
            try {
                URLClassLoader loader = new URLClassLoader(new URL[]{jar.toUri().toURL()},
                        PluginHost.class.getClassLoader());
                ServiceLoader<PluginApi> services = ServiceLoader.load(PluginApi.class, loader);
                for (PluginApi plugin : services) {
                    DefaultContext context = new DefaultContext(Dirs.pluginDir().resolve(
                            jar.getFileName().toString().replace(".jar", "")), plugin.name());
                    plugin.onLoad(context);
                    LOADED.add(new LoadedPlugin(plugin, plugin.name(), plugin.version(), jar));
                    Logs.get().info("Plugin loaded: {} {}", plugin.name(), plugin.version());
                }
            } catch (Throwable t) {
                ERRORS.add(jar.getFileName() + ": " + t.getMessage());
                Logs.get().warn("Plugin failed: {}", t.toString());
            }
        }
    }

    public static void fireLaunch(String profileId, String versionId) {
        for (LoadedPlugin p : LOADED) {
            try {
                p.plugin().onLaunch(profileId, versionId);
            } catch (Exception e) {
                Logs.get().warn("Plugin {} onLaunch failed: {}", p.name(), e.toString());
            }
        }
    }

    public static void fireExit(String profileId, int code) {
        for (LoadedPlugin p : LOADED) {
            try {
                p.plugin().onExit(profileId, code);
            } catch (Exception e) {
                Logs.get().warn("Plugin {} onExit failed: {}", p.name(), e.toString());
            }
        }
    }

    private static final class DefaultContext implements PluginApi.PluginContext {
        private final Path data;
        private final String name;

        DefaultContext(Path data, String name) {
            this.data = data;
            this.name = name;
        }

        @Override
        public Path dataFolder() {
            try {
                Files.createDirectories(data);
            } catch (IOException ignored) {
            }
            return data;
        }

        @Override
        public Path launcherFolder() {
            return Dirs.root();
        }

        @Override
        public void log(String message) {
            Logs.get().info("[plugin {}] {}", name, message);
        }

        @Override
        public void addTheme(String themeName, Path cssFile) {
            THEMES.put(themeName, cssFile);
        }

        @Override
        public void addPage(String title, Supplier<Node> pageFactory) {
            PAGES.put(title, pageFactory);
        }
    }
}
