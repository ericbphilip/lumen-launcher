package io.lumen.launcher.auth;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Offline account identity. The UUID format matches the vanilla offline server format. */
public final class OfflineAuth {
    private OfflineAuth() {
    }

    public static UUID offlineUuid(String username) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(StandardCharsets.UTF_8));
    }

    public static String undashed(String uuid) {
        return uuid == null ? "" : uuid.replace("-", "");
    }

    public static String randomToken() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    public static boolean validUsername(String name) {
        return name != null && name.matches("[A-Za-z0-9_]{3,16}");
    }

    public static String sanitize(String name) {
        if (name == null) {
            return "";
        }
        return name.trim().replaceAll("[^A-Za-z0-9_]", "").substring(0, Math.min(16, name.trim().replaceAll("[^A-Za-z0-9_]", "").length()));
    }
}
