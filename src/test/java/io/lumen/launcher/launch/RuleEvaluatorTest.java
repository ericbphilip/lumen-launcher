package io.lumen.launcher.launch;

import io.lumen.launcher.model.VersionJson;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RuleEvaluatorTest {
    private static VersionJson.Rule rule(String action, String os, String arch) {
        VersionJson.Rule r = new VersionJson.Rule();
        r.action = action;
        if (os != null || arch != null) {
            r.os = new VersionJson.Os();
            r.os.name = os;
            r.os.arch = arch;
        }
        return r;
    }

    @Test
    void noRulesMeansAllowed() {
        assertTrue(RuleEvaluator.allowed(null, Map.of(), "windows", "x86_64", "10.0"));
        assertTrue(RuleEvaluator.allowed(List.of(), Map.of(), "windows", "x86_64", "10.0"));
    }

    @Test
    void allowWindowsOnly() {
        List<VersionJson.Rule> rules = List.of(rule("allow", "windows", null));
        assertTrue(RuleEvaluator.allowed(rules, Map.of(), "windows", "x86_64", "10.0"));
        assertFalse(RuleEvaluator.allowed(rules, Map.of(), "linux", "x86_64", "6.0"));
    }

    @Test
    void disallowBeatsAllow() {
        List<VersionJson.Rule> rules = List.of(
                rule("allow", "windows", null),
                rule("disallow", "windows", "x86"));
        assertTrue(RuleEvaluator.allowed(rules, Map.of(), "windows", "x86_64", "10.0"));
        assertFalse(RuleEvaluator.allowed(rules, Map.of(), "windows", "x86", "10.0"));
    }

    @Test
    void archRule() {
        List<VersionJson.Rule> rules = List.of(rule("allow", "windows", "x86_64"));
        assertTrue(RuleEvaluator.allowed(rules, Map.of(), "windows", "x86_64", "10.0"));
        assertFalse(RuleEvaluator.allowed(rules, Map.of(), "windows", "x86", "10.0"));
    }

    @Test
    void featureRule() {
        VersionJson.Rule r = new VersionJson.Rule();
        r.action = "allow";
        r.features = Map.of("is_demo_user", true);
        assertTrue(RuleEvaluator.allowed(List.of(r), Map.of("is_demo_user", true), "windows", "x86_64", "10"));
        assertFalse(RuleEvaluator.allowed(List.of(r), Map.of("is_demo_user", false), "windows", "x86_64", "10"));
        assertFalse(RuleEvaluator.allowed(List.of(r), Map.of(), "windows", "x86_64", "10"));
    }

    @Test
    void osVersionRegex() {
        VersionJson.Rule r = rule("allow", "windows", null);
        r.os.version = "^10\\.";
        assertTrue(RuleEvaluator.allowed(List.of(r), Map.of(), "windows", "x86_64", "10.0.22631"));
        assertFalse(RuleEvaluator.allowed(List.of(r), Map.of(), "windows", "x86_64", "6.1"));
    }

    @Test
    void currentOsIsKnown() {
        assertTrue(List.of("windows", "linux", "osx").contains(RuleEvaluator.osName()));
        assertTrue(List.of("x86", "x86_64", "arm64").contains(RuleEvaluator.osArch()));
    }
}
