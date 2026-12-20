package io.lumen.launcher.auth;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OfflineAuthTest {
    @Test
    void offlineUuidMatchesVanillaFormat() {
        UUID expected = UUID.nameUUIDFromBytes("OfflinePlayer:Notch".getBytes(StandardCharsets.UTF_8));
        assertEquals(expected, OfflineAuth.offlineUuid("Notch"));
        assertEquals(3, OfflineAuth.offlineUuid("Notch").version());
    }

    @Test
    void offlineUuidIsStableAndNameDependent() {
        assertEquals(OfflineAuth.offlineUuid("Alex"), OfflineAuth.offlineUuid("Alex"));
        assertNotEquals(OfflineAuth.offlineUuid("Alex"), OfflineAuth.offlineUuid("Steve"));
    }

    @Test
    void undashedUuidHas32HexChars() {
        String uuid = OfflineAuth.undashed(OfflineAuth.offlineUuid("Steve").toString());
        assertEquals(32, uuid.length());
        assertTrue(uuid.matches("[0-9a-f]{32}"));
    }

    @Test
    void usernameRules() {
        assertTrue(OfflineAuth.validUsername("Steve_123"));
        assertFalse(OfflineAuth.validUsername("ab"));
        assertFalse(OfflineAuth.validUsername("has space"));
        assertFalse(OfflineAuth.validUsername("too_long_username_here"));
    }
}
