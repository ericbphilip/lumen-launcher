package io.lumen.launcher.java;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Fs;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.core.Settings;
import io.lumen.launcher.download.Downloader;
import io.lumen.launcher.download.Progress;
import io.lumen.launcher.model.VersionJson;
import io.lumen.launcher.profiles.Profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds installed Java runtimes and downloads the right Temurin runtime when needed. */
public final class JavaManager {
    public record JavaInstall(Path exe, int major, String version, String vendor) {
        public String label() {
            return "Java " + major + "  ·  " + vendor + "  ·  " + exe;
        }
    }

    public static class JavaException extends Exception {
        public JavaException(String message) {
            super(message);
        }
    }

    private static List<JavaInstall> cache;

    private JavaManager() {
    }

    public static synchronized List<JavaInstall> installed(boolean refresh) {
        if (cache != null && !refresh) {
            return cache;
        }
        Set<Path> candidates = new LinkedHashSet<>();
        addJdkHome(candidates, System.getProperty("java.home"));
        addJdkHome(candidates, System.getenv("JAVA_HOME"));
        for (Path p : scanRoots()) {
            addJdkHome(candidates, p.toString());
            if (Files.isDirectory(p)) {
                try (var s = Files.list(p)) {
                    s.filter(Files::isDirectory).sorted().forEach(d -> addJdkHome(candidates, d.toString()));
                } catch (IOException ignored) {
                }
            }
        }
        if (Files.isDirectory(Dirs.javaRuntimes())) {
            try (var s = Files.list(Dirs.javaRuntimes())) {
                s.filter(Files::isDirectory).forEach(d -> addJdkHome(candidates, d.toString()));
            } catch (IOException ignored) {
            }
        }
        List<JavaInstall> found = new ArrayList<>();
        Set<String> versions = new LinkedHashSet<>();
        for (Path exe : candidates) {
            JavaInstall install = probe(exe);
            if (install != null && versions.add(install.major + "|" + install.version)) {
                found.add(install);
            }
        }
        found.sort((a, b) -> Integer.compare(b.major, a.major));
        cache = found;
        return found;
    }

    public static List<JavaInstall> installed() {
        return installed(false);
    }

    private static void addJdkHome(Set<Path> out, String home) {
        if (home == null || home.isBlank()) {
            return;
        }
        Path exe = Path.of(home, "bin", isWindows() ? "java.exe" : "java");
        if (Files.isRegularFile(exe)) {
            out.add(exe);
        }
    }

    private static List<Path> scanRoots() {
        List<Path> roots = new ArrayList<>();
        String pf = System.getenv("ProgramFiles");
        String pf86 = System.getenv("ProgramFiles(x86)");
        String local = System.getenv("LOCALAPPDATA");
        for (String base : new String[]{pf, pf86}) {
            if (base != null) {
                roots.add(Path.of(base, "Java"));
                roots.add(Path.of(base, "Eclipse Adoptium"));
                roots.add(Path.of(base, "Microsoft"));
                roots.add(Path.of(base, "Zulu"));
                roots.add(Path.of(base, "BellSoft"));
                roots.add(Path.of(base, "Amazon Corretto"));
            }
        }
        if (local != null) {
            roots.add(Path.of(local, "Programs", "Eclipse Adoptium"));
            roots.add(Path.of(local, "Programs", "Java"));
        }
        return roots;
    }

    public static JavaInstall probe(Path exe) {
        if (exe == null || !Files.isRegularFile(exe)) {
            return null;
        }
        try {
            Process p = new ProcessBuilder(exe.toString(), "-version")
                    .redirectErrorStream(true).start();
            String output = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            p.waitFor(8, java.util.concurrent.TimeUnit.SECONDS);
            String version = parseVersion(output);
            if (version == null) {
                return null;
            }
            int major = parseMajor(version);
            String vendor = "Java";
            if (output.contains("Temurin") || output.contains("Adoptium")) {
                vendor = "Eclipse Temurin";
            } else if (output.contains("Microsoft")) {
                vendor = "Microsoft";
            } else if (output.contains("Zulu")) {
                vendor = "Azul Zulu";
            } else if (output.contains("Corretto")) {
                vendor = "Amazon Corretto";
            } else if (output.contains("GraalVM")) {
                vendor = "GraalVM";
            }
            return new JavaInstall(exe, major, version, vendor);
        } catch (Exception e) {
            return null;
        }
    }

    public static String test(Path exe) {
        JavaInstall install = probe(exe);
        if (install == null) {
            return "FAILED: no Java found at " + exe;
        }
        return "OK: Java " + install.major + " (" + install.version + "), " + install.vendor;
    }

    static String parseVersion(String output) {
        Matcher m = Pattern.compile("version \"([^\"]+)\"").matcher(output);
        if (m.find()) {
            return m.group(1);
        }
        return null;
    }

    static int parseMajor(String version) {
        try {
            if (version.startsWith("1.")) {
                return Integer.parseInt(version.split("\\.")[1]);
            }
            String cut = version.split("[.\\-_+]")[0];
            return Integer.parseInt(cut);
        } catch (Exception e) {
            return 0;
        }
    }

    public static int requiredMajor(VersionJson v) {
        if (v != null && v.javaVersion != null && v.javaVersion.majorVersion > 0) {
            return v.javaVersion.majorVersion;
        }
        return 8;
    }

    /** Profile override first, then a matching runtime, then a download. */
    public static JavaInstall resolve(Profile profile, VersionJson version, Progress progress)
            throws JavaException {
        int required = requiredMajor(version);
        String override = profile != null && profile.javaPath != null && !profile.javaPath.isBlank()
                ? profile.javaPath : Settings.get().javaPathOverride;
        if (override != null && !override.isBlank()) {
            Path exe = Path.of(override);
            if (Files.isDirectory(exe)) {
                exe = exe.resolve("bin").resolve(isWindows() ? "java.exe" : "java");
            }
            JavaInstall install = probe(exe);
            if (install != null) {
                return install;
            }
            throw new JavaException("The Java path for this profile is not valid: " + override);
        }
        List<JavaInstall> all = installed();
        JavaInstall best = null;
        for (JavaInstall i : all) {
            if (i.major == required) {
                return i;
            }
            if (i.major > required && (best == null || i.major < best.major)) {
                best = i;
            }
        }
        if (best != null) {
            return best;
        }
        if (io.lumen.launcher.core.Net.isOnline()) {
            try {
                return download(required, progress);
            } catch (Exception e) {
                throw new JavaException("Java " + required + " is needed but could not be downloaded: " + e.getMessage());
            }
        }
        throw new JavaException("Minecraft " + (version == null ? "" : version.id) + " needs Java " + required
                + ", and no such Java is installed. Connect to the internet or set a Java path in Settings.");
    }

    public static JavaInstall download(int major, Progress progress) throws Exception {
        if (progress == null) {
            progress = new Progress();
        }
        progress.reset("Java " + major);
        Path cacheFile = Dirs.cache().resolve("temurin-jre-" + major + ".zip");
        String base = "https://api.adoptium.net/v3/binary/latest/" + major
                + "/ga/windows/x64/jre/hotspot/normal/eclipse?project=jdk";
        Downloader.Job job = new Downloader.Job("Java " + major, base, cacheFile, null, 0);
        Downloader.Result result = Downloader.downloadAll(List.of(job), progress, () -> false, 1);
        if (!result.ok()) {
            Path fallback = Dirs.cache().resolve("temurin-jdk-" + major + ".zip");
            String jdkUrl = base.replace("/jre/", "/jdk/");
            Downloader.Result second = Downloader.downloadAll(
                    List.of(new Downloader.Job("Java " + major + " (JDK)", jdkUrl, fallback, null, 0)),
                    progress, () -> false, 1);
            if (!second.ok()) {
                throw new IOException(result.errors.isEmpty() ? "download failed" : result.errors.get(0));
            }
            cacheFile = fallback;
        }
        Path dest = Dirs.javaRuntimes().resolve("temurin-" + major + "-" + System.currentTimeMillis());
        progress.stage = "Unpacking Java " + major;
        Fs.unzip(cacheFile, dest, null);
        Path exe = findJavaExe(dest);
        if (exe == null) {
            throw new IOException("The downloaded Java package did not contain java.exe");
        }
        JavaInstall install = probe(exe);
        if (install == null) {
            throw new IOException("The downloaded Java cannot run");
        }
        Logs.get().info("Installed {} at {}", install.version(), exe);
        cache = null;
        return install;
    }

    public static Path findJavaExe(Path root) {
        try (var walk = Files.walk(root, 5)) {
            return walk.filter(p -> p.getFileName().toString().equals(isWindows() ? "java.exe" : "java"))
                    .filter(p -> p.getParent() != null && "bin".equals(p.getParent().getFileName().toString()))
                    .findFirst().orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    public static String diagnostics() {
        StringBuilder sb = new StringBuilder();
        sb.append("Windows: ").append(System.getProperty("os.name")).append(' ')
                .append(System.getProperty("os.version")).append('\n');
        sb.append("Arch: ").append(System.getProperty("os.arch")).append('\n');
        long max = Runtime.getRuntime().maxMemory() / (1024 * 1024);
        sb.append("Launcher max heap: ").append(max).append(" MB\n");
        sb.append("Java runtimes:\n");
        for (JavaInstall i : installed()) {
            sb.append("  ").append(i.label()).append('\n');
        }
        return sb.toString();
    }
}
