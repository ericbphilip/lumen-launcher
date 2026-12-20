package io.lumen.launcher.launch;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Reads a game log and explains the most likely cause in plain words. */
public final class CrashAnalyzer {
    /** The one thing the "Fix it" button can do for this crash. */
    public enum Fix { NONE, RAISE_RAM, DISABLE_MODS, VERIFY_FILES, RESET_JAVA, OPEN_ACCOUNTS }

    public record CrashReport(boolean crashed, String title, String explanation,
                              List<String> suggestions, List<String> lines, Fix fix) {
        public String asText() {
            StringBuilder sb = new StringBuilder();
            sb.append(title).append("\n\n").append(explanation).append("\n\nSuggestions:\n");
            for (String s : suggestions) {
                sb.append("- ").append(s).append('\n');
            }
            if (!lines.isEmpty()) {
                sb.append("\nEvidence:\n");
                for (String l : lines) {
                    sb.append(l).append('\n');
                }
            }
            return sb.toString();
        }
    }

    private CrashAnalyzer() {
    }

    public static CrashReport analyze(String log, int exitCode) {
        String text = log == null ? "" : log;
        String lower = text.toLowerCase(Locale.ROOT);
        List<String> evidence = new ArrayList<>();
        if (exitCode == 0 && !lower.contains("exception") && !lower.contains("error")) {
            return new CrashReport(false, "The game closed normally.",
                    "Nothing looks broken. Exit code 0 means the game shut down without an error.",
                    List.of(), List.of(), Fix.NONE);
        }

        if (lower.contains("unsupportedclassversionerror") || lower.contains("class file version")
                || lower.contains("has been compiled by a more recent version")) {
            evidence.addAll(grep(text, "UnsupportedClassVersionError", "class file version"));
            return new CrashReport(true, "Java is too old for this version.",
                    "The game tried to start with a Java version that cannot read its files.",
                    List.of("Open Settings, then Java, and pick a newer Java or let the launcher download one.",
                            "Minecraft 1.21+ needs Java 21. Very old versions need Java 8."), evidence, Fix.RESET_JAVA);
        }
        if (lower.contains("outofmemoryerror") || lower.contains("java heap space")
                || lower.contains("failed to allocate")) {
            evidence.addAll(grep(text, "OutOfMemoryError", "Java heap space", "Failed to allocate"));
            return new CrashReport(true, "The game ran out of memory.",
                    "Minecraft asked for more memory than the profile allows.",
                    List.of("Raise the memory slider for this profile (6 GB is normal for modded).",
                            "Close other programs that use a lot of memory.",
                            "Remove heavy mods or use a lighter shader pack."), evidence, Fix.RAISE_RAM);
        }
        if (lower.contains("missing or unsupported mandatory dependencies")
                || lower.contains("incompatible mod set") || lower.contains("mod resolution")
                || lower.contains("duplicate mods")) {
            evidence.addAll(grep(text, "missing or unsupported", "Incompatible mod", "duplicate mods"));
            return new CrashReport(true, "A mod is missing something.",
                    "One or more mods need another mod, or need a different version.",
                    List.of("Open Mods and look for yellow warnings.",
                            "Install the missing dependency or remove the mod.",
                            "Try Safe mode to see if the game starts without mods."), evidence, Fix.DISABLE_MODS);
        }
        if (lower.contains("mixin") && (lower.contains("apply") || lower.contains("failed"))) {
            evidence.addAll(grep(text, "Mixin", "mixin"));
            return new CrashReport(true, "A mod failed to load.",
                    "A mixin (a patch a mod makes to the game) could not be applied.",
                    List.of("Check that every mod matches this Minecraft version and loader.",
                            "Remove the newest mod you added.",
                            "Use Safe mode to confirm the game runs without mods."), evidence, Fix.DISABLE_MODS);
        }
        if (lower.contains("pixel format not accelerated") || lower.contains("glfw error")
                || lower.contains("failed to create window") || lower.contains("opengl")) {
            evidence.addAll(grep(text, "Pixel format", "GLFW", "OpenGL"));
            return new CrashReport(true, "The graphics driver refused to open a window.",
                    "Minecraft could not create a graphics context.",
                    List.of("Update your graphics driver.",
                            "Start the game in windowed mode with a small resolution.",
                            "Close programs that hook into games (overlays, capture tools)."), evidence, Fix.NONE);
        }
        if (lower.contains("couldn't download") || lower.contains("failed to download")
                || lower.contains("connection reset") || lower.contains("unknownhostexception")) {
            evidence.addAll(grep(text, "download", "Connection reset", "UnknownHost"));
            return new CrashReport(true, "A game file is missing or cannot be downloaded.",
                    "A library or asset did not arrive.",
                    List.of("Check your internet connection.",
                            "Run Verify files for this profile.",
                            "Try again later if the download server is busy."), evidence, Fix.VERIFY_FILES);
        }
        if (lower.contains("nosuchmethoderror") || lower.contains("noclassdeffounderror")
                || lower.contains("classnotfoundexception")) {
            evidence.addAll(grep(text, "NoSuchMethodError", "NoClassDefFoundError", "ClassNotFoundException"));
            return new CrashReport(true, "A library or mod does not match.",
                    "The game loaded a file that expects a different Minecraft or loader version.",
                    List.of("Check that all mods are for this exact Minecraft version.",
                            "Run Verify files to repair libraries.",
                            "Remove recently added mods."), evidence, Fix.VERIFY_FILES);
        }
        if (lower.contains("auth") && (lower.contains("invalid") || lower.contains("401"))) {
            evidence.addAll(grep(text, "auth", "401"));
            return new CrashReport(true, "The account was rejected.",
                    "The game could not use the selected account.",
                    List.of("Switch to an offline account in Accounts.",
                            "Sign in with Microsoft again if you use an online account."), evidence, Fix.OPEN_ACCOUNTS);
        }

        evidence.addAll(grep(text, "Exception", "Error", "Caused by"));
        return new CrashReport(true, "Minecraft stopped with an error.",
                "The launcher could not match the log to a known problem. The lines below may help.",
                List.of("Copy the report and share it with the mod or launcher author.",
                        "Try Safe mode to rule out mods.",
                        "Update Java and your graphics driver."), evidence, Fix.DISABLE_MODS);
    }

    private static List<String> grep(String text, String... needles) {
        List<String> out = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String lower = line.toLowerCase(Locale.ROOT);
            for (String needle : needles) {
                if (lower.contains(needle.toLowerCase(Locale.ROOT))) {
                    out.add(line.trim());
                    break;
                }
            }
            if (out.size() >= 8) {
                break;
            }
        }
        return out;
    }

    /** Latest crash report text from the profile's crash-reports folder, if any. */
    public static String latestCrashReport(Path gameDir) {
        Path dir = gameDir.resolve("crash-reports");
        if (!Files.isDirectory(dir)) {
            return "";
        }
        try (var list = Files.list(dir)) {
            Path newest = list.filter(Files::isRegularFile)
                    .max((a, b) -> Long.compare(a.toFile().lastModified(), b.toFile().lastModified()))
                    .orElse(null);
            if (newest == null) {
                return "";
            }
            String text = Files.readString(newest);
            return text.length() > 60_000 ? text.substring(0, 60_000) : text;
        } catch (Exception e) {
            return "";
        }
    }

    public static String describeExit(int code) {
        if (code == 0) {
            return "The game closed normally.";
        }
        if (code == 1) {
            return "The game closed with an error (exit code 1).";
        }
        if (code == -1) {
            return "The game was stopped by the launcher.";
        }
        return "The game stopped with exit code " + code + ".";
    }

    public static String tail(String log, int lines) {
        if (log == null) {
            return "";
        }
        String[] all = log.split("\\R");
        int from = Math.max(0, all.length - lines);
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < all.length; i++) {
            sb.append(all[i]).append('\n');
        }
        return sb.toString();
    }

}
