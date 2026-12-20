package io.lumen.launcher.launch;

import io.lumen.launcher.model.VersionJson;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Vanilla rule evaluation for libraries and arguments. */
public final class RuleEvaluator {
    private RuleEvaluator() {
    }

    public static String osName() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            return "windows";
        }
        if (os.contains("mac") || os.contains("darwin")) {
            return "osx";
        }
        return "linux";
    }

    public static String osArch() {
        String arch = System.getProperty("os.arch", "").toLowerCase();
        if (arch.contains("aarch64") || arch.contains("arm64")) {
            return "arm64";
        }
        if (arch.contains("64")) {
            return "x86_64";
        }
        return "x86";
    }

    public static boolean allowed(List<VersionJson.Rule> rules) {
        return allowed(rules, Map.of(), osName(), osArch(), System.getProperty("os.version", ""));
    }

    public static boolean allowed(List<VersionJson.Rule> rules, Map<String, Boolean> features,
                                  String osName, String osArch, String osVersion) {
        if (rules == null || rules.isEmpty()) {
            return true;
        }
        boolean allowed = false;
        for (VersionJson.Rule rule : rules) {
            if (!matches(rule, features, osName, osArch, osVersion)) {
                continue;
            }
            allowed = "allow".equals(rule.action);
        }
        return allowed;
    }

    private static boolean matches(VersionJson.Rule rule, Map<String, Boolean> features,
                                   String osName, String osArch, String osVersion) {
        if (rule.os != null) {
            if (rule.os.name != null && !rule.os.name.equalsIgnoreCase(osName)) {
                return false;
            }
            if (rule.os.arch != null) {
                String wanted = rule.os.arch.toLowerCase();
                boolean archMatch = wanted.equals(osArch.toLowerCase())
                        || (wanted.equals("x86") && osArch.equals("x86"))
                        || (wanted.equals("x86_64") && osArch.equals("x86_64"));
                if (!archMatch) {
                    return false;
                }
            }
            if (rule.os.version != null && !rule.os.version.isBlank()) {
                try {
                    if (!Pattern.compile(rule.os.version).matcher(osVersion).find()) {
                        return false;
                    }
                } catch (Exception ignored) {
                    // A bad official regex must not crash the launcher.
                }
            }
        }
        if (rule.features != null) {
            for (Map.Entry<String, Boolean> e : rule.features.entrySet()) {
                boolean actual = features.getOrDefault(e.getKey(), false);
                if (actual != e.getValue()) {
                    return false;
                }
            }
        }
        return true;
    }
}
