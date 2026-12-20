package io.lumen.launcher.content;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.profiles.Profile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ImporterTest {
    @TempDir
    Path temp;

    private Path fakeGameDir(String name) throws Exception {
        Path dir = temp.resolve(name);
        Files.createDirectories(dir.resolve("mods"));
        Files.createDirectories(dir.resolve("saves/My World"));
        Files.createDirectories(dir.resolve("versions/1.20.1"));
        Files.writeString(dir.resolve("options.txt"), "lang:en_us\n");
        Files.writeString(dir.resolve("mods/sodium.jar"), "x");
        Files.writeString(dir.resolve("mods/lithium.jar"), "x");
        Files.writeString(dir.resolve("saves/My World/level.dat"), "x");
        Files.writeString(dir.resolve("servers.dat"), "x");
        Files.writeString(dir.resolve("versions/1.20.1/1.20.1.json"), "{}");
        return dir;
    }

    @Test
    void inspectsAndCopiesModsWorldsAndServers() throws Exception {
        Path source = fakeGameDir("other/.minecraft");
        Importer.Found found = Importer.inspect(source, "Minecraft Launcher", "Default");
        assertNotNull(found);
        assertEquals(2, found.mods());
        assertEquals(1, found.worlds());
        assertTrue(found.servers());
        assertEquals("1.20.1", found.versionId());
        assertEquals("vanilla", found.loader());

        Dirs.init(temp.resolve("lumen"), true);
        Profile profile = new Profile();
        profile.id = "import-test";
        int copied = Importer.copyInto(found, profile);
        assertEquals(4, copied, "2 mods, 1 world and servers.dat");
        assertTrue(Files.exists(profile.modsDir().resolve("sodium.jar")));
        assertTrue(Files.exists(profile.savesDir().resolve("My World/level.dat")));
        assertTrue(Files.exists(profile.gameDir().resolve("servers.dat")));
        // Source files stay where they are.
        assertTrue(Files.exists(source.resolve("mods/sodium.jar")));
        // Second run does not overwrite what is already there.
        assertEquals(0, Importer.copyInto(found, profile));
    }

    @Test
    void rejectsFoldersThatAreNotGameFolders() throws Exception {
        Path empty = Files.createDirectories(temp.resolve("empty"));
        assertFalse(Importer.looksLikeGameDir(empty));
        assertNull(Importer.inspect(empty, "Folder", "Nothing"));
        assertNull(Importer.inspect(temp.resolve("missing"), "Folder", "Nothing"));
    }

    @Test
    void guessesLoaderFromVersionId() {
        assertEquals("fabric", Importer.guessLoader("fabric-loader-0.16.9-1.21"));
        assertEquals("forge", Importer.guessLoader("1.20.1-forge-47.2.0"));
        assertEquals("neoforge", Importer.guessLoader("neoforge-21.1.1"));
        assertEquals("quilt", Importer.guessLoader("quilt-loader-0.26-1.20.1"));
        assertEquals("vanilla", Importer.guessLoader("1.20.1"));
        assertEquals("vanilla", Importer.guessLoader(""));
    }
}
