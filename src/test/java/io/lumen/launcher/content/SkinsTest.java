package io.lumen.launcher.content;

import io.lumen.launcher.core.Dirs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SkinsTest {
    @TempDir
    Path temp;

    private Path png(String name, int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Path file = temp.resolve(name);
        ImageIO.write(img, "png", file.toFile());
        return file;
    }

    @Test
    void acceptsOnlyStandardSkinSizes() throws Exception {
        assertTrue(Skins.validSkin(png("good64.png", 64, 64)));
        assertTrue(Skins.validSkin(png("good32.png", 64, 32)));
        assertFalse(Skins.validSkin(png("small.png", 32, 32)));
        assertFalse(Skins.validSkin(png("wide.png", 128, 128)));
        Path text = temp.resolve("not-a-png.txt");
        Files.writeString(text, "hello");
        assertFalse(Skins.validSkin(text));
        assertFalse(Skins.validSkin(temp.resolve("missing.png")));
    }

    @Test
    void importCopiesSkinIntoDataFolder() throws Exception {
        Dirs.init(temp.resolve("lumen"), true);
        Path source = png("my skin.png", 64, 64);
        Path saved = Skins.importSkin(source, "Eric P.");
        assertTrue(Files.exists(saved));
        assertEquals("Eric_P_.png", saved.getFileName().toString());
        assertEquals(Dirs.skins(), saved.getParent());
        assertThrows(java.io.IOException.class, () -> Skins.importSkin(png("bad.png", 32, 32), "Eric"));
    }
}
