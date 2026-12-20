package io.lumen.launcher.launch;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import io.lumen.launcher.core.Json;
import io.lumen.launcher.model.VersionJson;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** Turns version JSON argument templates into a concrete command line. */
public final class Arguments {
    private Arguments() {
    }

    public static List<String> collect(List<JsonElement> items, Map<String, String> vars,
                                       Map<String, Boolean> features) {
        List<String> out = new ArrayList<>();
        if (items == null) {
            return out;
        }
        for (JsonElement item : items) {
            if (item == null) {
                continue;
            }
            if (item.isJsonPrimitive()) {
                addReplaced(out, item.getAsString(), vars);
                continue;
            }
            if (!item.isJsonObject()) {
                continue;
            }
            JsonObject obj = item.getAsJsonObject();
            List<VersionJson.Rule> rules = rules(obj.get("rules"));
            if (!RuleEvaluator.allowed(rules, features,
                    RuleEvaluator.osName(), RuleEvaluator.osArch(), System.getProperty("os.version", ""))) {
                continue;
            }
            JsonElement value = obj.get("value");
            if (value == null) {
                continue;
            }
            if (value.isJsonPrimitive()) {
                addReplaced(out, value.getAsString(), vars);
            } else if (value.isJsonArray()) {
                JsonArray arr = value.getAsJsonArray();
                for (JsonElement e : arr) {
                    if (e.isJsonPrimitive()) {
                        addReplaced(out, e.getAsString(), vars);
                    }
                }
            }
        }
        return out;
    }

    private static List<VersionJson.Rule> rules(JsonElement element) {
        if (element == null || !element.isJsonArray()) {
            return null;
        }
        try {
            return Json.GSON.fromJson(element, new TypeToken<List<VersionJson.Rule>>() {
            }.getType());
        } catch (Exception e) {
            return null;
        }
    }

    /** Legacy versions used one whitespace separated string. Split first, substitute later. */
    public static List<String> splitLegacy(String line, Map<String, String> vars) {
        List<String> out = new ArrayList<>();
        if (line == null || line.isBlank()) {
            return out;
        }
        for (String token : line.trim().split("\\s+")) {
            addReplaced(out, token, vars);
        }
        return out;
    }

    public static String replace(String template, Map<String, String> vars) {
        if (template == null) {
            return "";
        }
        String result = template;
        for (Map.Entry<String, String> e : vars.entrySet()) {
            String value = e.getValue() == null ? "" : e.getValue();
            result = result.replace("${" + e.getKey() + "}", value);
        }
        return result;
    }

    private static void addReplaced(List<String> out, String raw, Map<String, String> vars) {
        String value = replace(raw, vars);
        if (!value.isEmpty()) {
            out.add(value);
        }
    }

    /** Join classpath entries, dropping duplicates and empty entries. */
    public static String classpath(List<String> entries) {
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String e : entries) {
            if (e != null && !e.isBlank()) {
                unique.add(e);
            }
        }
        return String.join(System.getProperty("path.separator"), unique);
    }

    public static boolean looksLikePlaceholder(String token) {
        return token != null && token.matches(".*\\$\\{[^}]+}.*");
    }
}
