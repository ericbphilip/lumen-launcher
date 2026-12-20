package io.lumen.launcher.launch;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CrashAnalyzerTest {
    @Test
    void normalExitIsNotACrash() {
        CrashAnalyzer.CrashReport r = CrashAnalyzer.analyze("Stopping!\nGame closed.", 0);
        assertFalse(r.crashed());
        assertTrue(r.title().toLowerCase().contains("closed"));
    }

    @Test
    void detectsOldJava() {
        CrashAnalyzer.CrashReport r = CrashAnalyzer.analyze(
                "Exception in thread \"main\" java.lang.UnsupportedClassVersionError: "
                        + "net/minecraft/client/main/Main has been compiled by a more recent version", 1);
        assertTrue(r.crashed());
        assertTrue(r.title().toLowerCase().contains("java"));
        assertFalse(r.suggestions().isEmpty());
    }

    @Test
    void detectsOutOfMemory() {
        CrashAnalyzer.CrashReport r = CrashAnalyzer.analyze(
                "java.lang.OutOfMemoryError: Java heap space\n\tat net.minecraft.client.Minecraft.run", 1);
        assertTrue(r.title().toLowerCase().contains("memory"));
        assertTrue(r.suggestions().stream().anyMatch(s -> s.toLowerCase().contains("memory")));
    }

    @Test
    void detectsMissingModDependency() {
        CrashAnalyzer.CrashReport r = CrashAnalyzer.analyze(
                "Incompatible mod set!\nMissing or unsupported mandatory dependencies:\n\tMod 'x' requires 'y'",
                1);
        assertTrue(r.title().toLowerCase().contains("mod"));
    }

    @Test
    void detectsMixinFailure() {
        CrashAnalyzer.CrashReport r = CrashAnalyzer.analyze(
                "org.spongepowered.asm.mixin.throwables.MixinApplyError: Mixin apply failed", 1);
        assertTrue(r.crashed());
        assertFalse(r.lines().isEmpty());
    }

    @Test
    void fallbackKeepsEvidence() {
        CrashAnalyzer.CrashReport r = CrashAnalyzer.analyze("java.lang.RuntimeException: boom\nCaused by: x", 1);
        assertTrue(r.crashed());
        assertTrue(r.asText().contains("RuntimeException"));
    }

    @Test
    void describeExitCodes() {
        assertEquals("The game closed normally.", CrashAnalyzer.describeExit(0));
        assertTrue(CrashAnalyzer.describeExit(1).contains("1"));
    }

    @Test
    void tailKeepsLastLines() {
        String text = "a\nb\nc\nd";
        assertEquals("c\nd\n", CrashAnalyzer.tail(text, 2));
    }
}
