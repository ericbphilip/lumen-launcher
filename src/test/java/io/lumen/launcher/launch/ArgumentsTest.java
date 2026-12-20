package io.lumen.launcher.launch;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import io.lumen.launcher.core.Json;
import io.lumen.launcher.model.VersionJson;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ArgumentsTest {
    private static JsonElement plain(String value) {
        return new JsonPrimitive(value);
    }

    private static JsonElement withRules(JsonElement value, List<VersionJson.Rule> rules) {
        JsonObject o = new JsonObject();
        o.add("value", value);
        o.add("rules", Json.GSON.toJsonTree(rules));
        return o;
    }

    @Test
    void replacesVariables() {
        String out = Arguments.replace("-Dfoo=${game_directory}/bar", Map.of("game_directory", "C:/Games"));
        assertEquals("-Dfoo=C:/Games/bar", out);
    }

    @Test
    void legacySplitKeepsSpacesAfterSubstitution() {
        List<String> args = Arguments.splitLegacy("--username ${auth_player_name} --gameDir ${game_directory}",
                Map.of("auth_player_name", "Steve", "game_directory", "C:/Users/Eric B. Philip/.minecraft"));
        assertEquals(4, args.size());
        assertEquals("C:/Users/Eric B. Philip/.minecraft", args.get(3));
    }

    @Test
    void collectsStringsArraysAndRules() {
        JsonArray array = new JsonArray();
        array.add("--width");
        array.add("${resolution_width}");

        JsonObject arrayItem = new JsonObject();
        arrayItem.add("value", array);
        List<String> args = Arguments.collect(List.of(plain("--username"), arrayItem, plain("ignored")),
                Map.of("resolution_width", "1280"), Map.of());
        // 'ignored' is plain and kept; arrays expand.
        assertEquals(List.of("--username", "--width", "1280", "ignored"), args);
    }

    @Test
    void featureRuleHidesArg() {
        VersionJson.Rule r = new VersionJson.Rule();
        r.action = "allow";
        r.features = Map.of("is_demo_user", true);
        List<JsonElement> items = List.of(withRules(plain("--demo"), List.of(r)));
        assertTrue(Arguments.collect(items, Map.of(), Map.of()).isEmpty());
        assertEquals(List.of("--demo"), Arguments.collect(items, Map.of(), Map.of("is_demo_user", true)));
    }

    @Test
    void disallowRuleFiltersArg() {
        VersionJson.Rule r = new VersionJson.Rule();
        r.action = "disallow";
        r.os = new VersionJson.Os();
        r.os.name = RuleEvaluator.osName();
        List<JsonElement> items = List.of(withRules(plain("--nope"), List.of(r)));
        assertTrue(Arguments.collect(items, Map.of(), Map.of()).isEmpty());
    }

    @Test
    void classpathDeduplicates() {
        String cp = Arguments.classpath(new ArrayList<>(List.of("a.jar", "b.jar", "a.jar", "")));
        assertEquals("a.jar" + System.getProperty("path.separator") + "b.jar", cp);
    }

    @Test
    void detectsUnreplacedPlaceholders() {
        assertTrue(Arguments.looksLikePlaceholder("${auth_player_name}"));
        assertFalse(Arguments.looksLikePlaceholder("Steve"));
    }
}
