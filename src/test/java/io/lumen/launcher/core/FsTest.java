package io.lumen.launcher.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class FsTest {
    @TempDir
    Path temp;

    @Test
    void sha1AndVerify() throws Exception {
        Path file = temp.resolve("a.txt");
        Files.writeString(file, "abc");
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", Fs.sha1(file));
        assertTrue(Fs.verify(file, "a9993e364706816aba3e25717850c26c9cd0d89d", 3));
        assertFalse(Fs.verify(file, "0000000000000000000000000000000000000000", 3));
        assertFalse(Fs.verify(file, "a9993e364706816aba3e25717850c26c9cd0d89d", 99));
    }

    @Test
    void atomicWriteReplacesContent() throws Exception {
        Path file = temp.resolve("deep/dir/settings.json");
        Fs.atomicWrite(file, "one".getBytes());
        Fs.atomicWrite(file, "two".getBytes());
        assertEquals("two", Files.readString(file));
        assertTrue(Files.isDirectory(file.getParent()));
    }

    @Test
    void zipAndUnzip() throws Exception {
        Path src = temp.resolve("world");
        Files.createDirectories(src.resolve("region"));
        Files.writeString(src.resolve("level.dat"), "level");
        Files.writeString(src.resolve("region/r.0.0.mca"), "chunk");
        Path zip = temp.resolve("world.zip");
        Fs.zipDir(src, zip);
        assertTrue(Files.size(zip) > 0);
        Path out = temp.resolve("out");
        Fs.unzip(zip, out, null);
        assertEquals("level", Files.readString(out.resolve("level.dat")));
        assertTrue(Files.exists(out.resolve("region/r.0.0.mca")));
    }

    @Test
    void humanSizes() {
        assertTrue(Fs.humanBytes(1536).startsWith("1.5 KB"));
        assertEquals("0s", Fs.humanTime(0));
        assertEquals("2m 5s", Fs.humanTime(125));
    }

    @Test
    void safeNamesRemoveIllegalCharacters() {
        assertEquals("a_b_c", Fs.safeName("a/b:c"));
        assertEquals("unnamed", Fs.safeName("   "));
    }
}
