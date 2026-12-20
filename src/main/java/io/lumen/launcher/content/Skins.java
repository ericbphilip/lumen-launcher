package io.lumen.launcher.content;

import io.lumen.launcher.auth.AccountStore;
import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Net;
import io.lumen.launcher.model.Account;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Add a skin to the selected account: upload a PNG or fetch the account's own skin. */
public final class Skins {
    private Skins() {
    }

    /** True when the file is a PNG with the standard 64x64 or legacy 64x32 skin size. */
    public static boolean validSkin(Path file) {
        try {
            BufferedImage img = ImageIO.read(file.toFile());
            if (img == null) {
                return false;
            }
            int w = img.getWidth();
            int h = img.getHeight();
            return w == 64 && (h == 64 || h == 32);
        } catch (Exception e) {
            return false;
        }
    }

    /** Copy a skin PNG into the launcher data folder and return the saved path. */
    public static Path importSkin(Path source, String accountName) throws IOException {
        if (source == null || !Files.isRegularFile(source)) {
            throw new IOException("Pick a skin PNG file first.");
        }
        if (!validSkin(source)) {
            throw new IOException("A skin must be a PNG image that is 64x64 pixels.");
        }
        Files.createDirectories(Dirs.skins());
        Path dest = Dirs.skins().resolve(safeName(accountName, "skin") + ".png");
        Files.copy(source, dest, StandardCopyOption.REPLACE_EXISTING);
        return dest;
    }

    /**
     * Download the skin that the Microsoft account uses in Minecraft and save it in the
     * launcher data folder. Offline accounts have no online skin.
     */
    public static Path fetchAccountSkin(Account account) throws Exception {
        if (account == null) {
            throw new IOException("Pick an account first.");
        }
        if (account.isOffline()) {
            throw new IOException("Offline accounts have no online skin. Upload your own skin PNG instead.");
        }
        String uuid = account.uuidUndashed();
        if (uuid.isBlank()) {
            throw new IOException("This account has no UUID.");
        }
        var profile = Net.getJson("https://sessionserver.mojang.com/session/minecraft/profile/" + uuid);
        String url = "";
        try {
            var textures = profile.getAsJsonObject().getAsJsonArray("properties").get(0).getAsJsonObject()
                    .get("value").getAsString();
            String decoded = new String(java.util.Base64.getDecoder().decode(textures),
                    java.nio.charset.StandardCharsets.UTF_8);
            var json = com.google.gson.JsonParser.parseString(decoded);
            url = json.getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN")
                    .get("url").getAsString();
        } catch (Exception e) {
            throw new IOException("This account has no skin set in Minecraft.");
        }
        if (url.isBlank()) {
            throw new IOException("This account has no skin set in Minecraft.");
        }
        byte[] bytes = Net.getBytes(url, 20);
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
        if (img == null || img.getWidth() != 64 || (img.getHeight() != 64 && img.getHeight() != 32)) {
            throw new IOException("The account skin could not be read.");
        }
        Files.createDirectories(Dirs.skins());
        Path dest = Dirs.skins().resolve(safeName(account.username, "account") + "-account.png");
        Files.write(dest, bytes);
        return dest;
    }

    /** Set the skin of an account and save the account list. A null path removes the skin. */
    public static void apply(Account account, Path skin) {
        if (account == null) {
            return;
        }
        account.skinPath = skin == null ? "" : skin.toString();
        AccountStore.get().save();
    }

    private static String safeName(String name, String fallback) {
        String safe = name == null ? "" : name.replaceAll("[^A-Za-z0-9_-]", "_");
        return safe.isBlank() ? fallback : safe;
    }
}
