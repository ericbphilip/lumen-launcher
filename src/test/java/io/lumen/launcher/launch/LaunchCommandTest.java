package io.lumen.launcher.launch;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.java.JavaManager;
import io.lumen.launcher.model.Account;
import io.lumen.launcher.model.VersionJson;
import io.lumen.launcher.profiles.Profile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LaunchCommandTest {
    @TempDir
    Path data;

    private Profile profile;
    private Account account;
    private JavaManager.JavaInstall java;

    @BeforeEach
    void setUp() {
        Dirs.init(data, true);
        profile = new Profile();
        profile.id = "test";
        profile.name = "Test";
        profile.versionId = "1.20.1";
        profile.ramMb = 4096;
        profile.jvmArgs = "-XX:+UseG1GC";
        profile.width = 1280;
        profile.height = 720;

        account = new Account();
        account.username = "Steve";
        account.uuid = "00000000000000000000000000000001";
        account.type = "offline";
        account.accessToken = "0";

        java = new JavaManager.JavaInstall(Path.of("java.exe"), 21, "21.0.5", "Test");
    }

    private VersionJson modernVersion() {
        VersionJson v = new VersionJson();
        v.id = "1.20.1";
        v.type = "release";
        v.mainClass = "net.minecraft.client.main.Main";
        v.releaseTime = "2023-06-12T00:00:00+00:00";
        v.arguments = new VersionJson.Arguments();
        v.arguments.game = new ArrayList<JsonElement>(List.of(
                arg("--username"), arg("${auth_player_name}"),
                arg("--version"), arg("${version_name}"),
                arg("--gameDir"), arg("${game_directory}"),
                arg("--assetsDir"), arg("${assets_root}"),
                arg("--uuid"), arg("${auth_uuid}"),
                arg("--accessToken"), arg("${auth_access_token}"),
                arg("--width"), arg("${resolution_width}"),
                arg("--height"), arg("${resolution_height}")));
        v.arguments.jvm = new ArrayList<>(List.of(
                arg("-Djava.library.path=${natives_directory}"),
                arg("-cp ${classpath}")));
        return v;
    }

    private static JsonElement arg(String value) {
        return new JsonPrimitive(value);
    }

    @Test
    void buildsModernCommand() {
        List<String> cmd = LaunchCommand.build(modernVersion(), profile, account, java, null);
        assertEquals("java.exe", cmd.get(0));
        assertTrue(cmd.contains("-Xmx4096M"));
        assertTrue(cmd.contains("-XX:+UseG1GC"));
        assertTrue(cmd.contains("net.minecraft.client.main.Main"));
        assertEquals("Steve", valueOf(cmd, "--username"));
        assertEquals("1.20.1", valueOf(cmd, "--version"));
        assertEquals(profile.gameDir().toString(), valueOf(cmd, "--gameDir"));
        assertEquals("00000000000000000000000000000001", valueOf(cmd, "--uuid"));
        assertTrue(indexOf(cmd, "-cp") < indexOf(cmd, "net.minecraft.client.main.Main"));
        assertTrue(cmd.stream().anyMatch(a -> a.startsWith("-Djava.library.path=")));
        assertTrue(cmd.stream().anyMatch(a -> a.startsWith("-Dlog4j2.formatMsgNoLookups=true")));
    }

    @Test
    void addsQuickPlayForModernVersions() {
        List<String> cmd = LaunchCommand.build(modernVersion(), profile, account, java, "mc.example.net:25565");
        assertEquals("mc.example.net:25565", valueOf(cmd, "--quickPlayMultiplayer"));
    }

    @Test
    void usesServerFlagsForLegacyVersions() {
        VersionJson v = modernVersion();
        v.releaseTime = "2016-02-29T00:00:00+00:00";
        v.id = "1.8.9";
        List<String> cmd = LaunchCommand.build(v, profile, account, java, "mc.example.net:25565");
        assertEquals("mc.example.net", valueOf(cmd, "--server"));
        assertEquals("25565", valueOf(cmd, "--port"));
        assertFalse(cmd.contains("--quickPlayMultiplayer"));
    }

    @Test
    void legacyArgumentsStringStillWorks() {
        VersionJson v = new VersionJson();
        v.id = "1.6.4";
        v.mainClass = "net.minecraft.client.main.Main";
        v.minecraftArguments = "--username ${auth_player_name} --gameDir ${game_directory}";
        List<String> cmd = LaunchCommand.build(v, profile, account, java, null);
        assertEquals("Steve", valueOf(cmd, "--username"));
        assertEquals(profile.gameDir().toString(), valueOf(cmd, "--gameDir"));
        assertTrue(cmd.contains("-cp"));
    }

    @Test
    void customResolutionGoesToGame() {
        List<String> cmd = LaunchCommand.build(modernVersion(), profile, account, java, null);
        assertEquals("1280", valueOf(cmd, "--width"));
        assertEquals("720", valueOf(cmd, "--height"));
    }

    @Test
    void quotedJvmArgumentsStayWhole() {
        assertEquals(List.of("-Dfoo=a b", "-Xmx2G"), LaunchCommand.splitArgs("-Dfoo=\"a b\" -Xmx2G"));
    }

    private static String valueOf(List<String> cmd, String key) {
        int i = cmd.indexOf(key);
        return i >= 0 && i + 1 < cmd.size() ? cmd.get(i + 1) : null;
    }

    private static int indexOf(List<String> cmd, String key) {
        return cmd.indexOf(key);
    }
}
