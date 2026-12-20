package io.lumen.launcher.auth;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.lumen.launcher.core.Net;
import io.lumen.launcher.model.Account;

import java.util.HashMap;
import java.util.Map;

/**
 * Microsoft device-code login (Xbox Live -> Minecraft services).
 * Needs an Azure application CLIENT_ID with "personal Microsoft accounts" enabled.
 * The launcher still works fully offline when no CLIENT_ID is configured.
 */
public final class MicrosoftAuth {
    public static final String DEVICE_CODE_URL =
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode";
    public static final String TOKEN_URL =
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
    public static final String XBL_URL = "https://user.auth.xboxlive.com/user/authenticate";
    public static final String XSTS_URL = "https://xsts.auth.xboxlive.com/xsts/authorize";
    public static final String MC_LOGIN_URL =
            "https://api.minecraftservices.com/authentication/login_with_xbox";
    public static final String MC_PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile";

    private MicrosoftAuth() {
    }

    public static class AuthException extends Exception {
        public AuthException(String message) {
            super(message);
        }
    }

    public record DeviceCode(String deviceCode, String userCode, String verificationUri,
                             int intervalSeconds, int expiresInSeconds, String message) {
    }

    public static DeviceCode start(String clientId) throws AuthException {
        if (clientId == null || clientId.isBlank()) {
            throw new AuthException("Microsoft login is not configured. Add an Azure CLIENT_ID in Settings.");
        }
        try {
            Map<String, String> form = new HashMap<>();
            form.put("client_id", clientId);
            form.put("scope", "XboxLive.signin offline_access");
            JsonObject res = Net.postForm(DEVICE_CODE_URL, form).getAsJsonObject();
            if (!res.has("device_code")) {
                throw new AuthException("Microsoft did not return a device code: " + res);
            }
            int interval = res.has("interval") ? res.get("interval").getAsInt() : 5;
            int expires = res.has("expires_in") ? res.get("expires_in").getAsInt() : 900;
            return new DeviceCode(res.get("device_code").getAsString(), res.get("user_code").getAsString(),
                    res.get("verification_uri").getAsString(), interval, expires,
                    res.has("message") ? res.get("message").getAsString() : "");
        } catch (AuthException e) {
            throw e;
        } catch (Exception e) {
            throw new AuthException("Cannot reach Microsoft login: " + e.getMessage());
        }
    }

    /** Blocking poll. Call from a background thread. */
    public static Account poll(DeviceCode code, String clientId) throws AuthException {
        long deadline = System.currentTimeMillis() + code.expiresInSeconds() * 1000L;
        int interval = Math.max(2, code.intervalSeconds());
        while (System.currentTimeMillis() < deadline) {
            try {
                Map<String, String> form = new HashMap<>();
                form.put("client_id", clientId);
                form.put("grant_type", "urn:ietf:params:oauth:grant-type:device_code");
                form.put("device_code", code.deviceCode());
                JsonObject token = Net.postForm(TOKEN_URL, form).getAsJsonObject();
                if (token.has("access_token")) {
                    return completeLogin(token, clientId);
                }
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "" : e.getMessage();
                if (msg.contains("authorization_pending")) {
                    // normal: user has not finished yet
                } else if (msg.contains("slow_down")) {
                    interval += 2;
                } else if (msg.contains("expired_token")) {
                    throw new AuthException("The login code expired. Try again.");
                } else if (msg.contains("authorization_declined")) {
                    throw new AuthException("Login was declined.");
                } else {
                    throw new AuthException("Microsoft login failed: " + Net.abbreviate(msg));
                }
            }
            try {
                Thread.sleep(interval * 1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AuthException("Login cancelled.");
            }
        }
        throw new AuthException("The login code timed out. Try again.");
    }

    public static Account refresh(Account old, String clientId) throws AuthException {
        if (old.refreshToken == null || old.refreshToken.isBlank()) {
            throw new AuthException("This account must sign in again.");
        }
        try {
            Map<String, String> form = new HashMap<>();
            form.put("client_id", clientId);
            form.put("grant_type", "refresh_token");
            form.put("refresh_token", old.refreshToken);
            form.put("scope", "XboxLive.signin offline_access");
            JsonObject token = Net.postForm(TOKEN_URL, form).getAsJsonObject();
            Account fresh = completeLogin(token, clientId);
            old.accessToken = fresh.accessToken;
            old.refreshToken = fresh.refreshToken;
            old.tokenExpiresAt = fresh.tokenExpiresAt;
            old.uuid = fresh.uuid;
            old.username = fresh.username;
            return old;
        } catch (AuthException e) {
            throw e;
        } catch (Exception e) {
            throw new AuthException("Token refresh failed: " + e.getMessage());
        }
    }

    private static Account completeLogin(JsonObject token, String clientId) throws Exception {
        String msAccess = token.get("access_token").getAsString();
        String refresh = token.has("refresh_token") ? token.get("refresh_token").getAsString() : "";
        long expiresIn = token.has("expires_in") ? token.get("expires_in").getAsLong() : 3600;
        String xblToken = xboxLive(msAccess);
        String[] xsts = xsts(xblToken);
        String mcToken = minecraftLogin(xsts[0], xsts[1]);
        JsonObject profile = Net.getJson(MC_PROFILE_URL, 15).getAsJsonObject();
        // Some responses wrap the profile; read defensively.
        JsonElement id = profile.get("id");
        JsonElement name = profile.get("name");
        if (id == null || name == null) {
            throw new AuthException("This Microsoft account does not own Minecraft: Java Edition.");
        }
        Account account = new Account();
        account.username = name.getAsString();
        account.uuid = id.getAsString();
        account.type = "microsoft";
        account.accessToken = mcToken;
        account.refreshToken = refresh;
        account.tokenExpiresAt = System.currentTimeMillis() + expiresIn * 1000;
        account.xuid = xsts.length > 2 ? xsts[2] : "";
        return account;
    }

    private static String xboxLive(String msAccess) throws Exception {
        JsonObject props = new JsonObject();
        props.addProperty("AuthMethod", "RPS");
        props.addProperty("SiteName", "user.auth.xboxlive.com");
        props.addProperty("RpsTicket", "d=" + msAccess);
        JsonObject body = new JsonObject();
        body.add("Properties", props);
        body.addProperty("RelyingParty", "http://auth.xboxlive.com");
        body.addProperty("TokenType", "JWT");
        JsonObject res = Net.postJson(XBL_URL, body.toString(), null).getAsJsonObject();
        return res.get("Token").getAsString();
    }

    /** Returns [xstsToken, uhs, xuid]. */
    private static String[] xsts(String xblToken) throws Exception {
        JsonObject props = new JsonObject();
        props.addProperty("SandboxId", "RETAIL");
        var tokens = new com.google.gson.JsonArray();
        tokens.add(xblToken);
        props.add("UserTokens", tokens);
        JsonObject body = new JsonObject();
        body.add("Properties", props);
        body.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
        body.addProperty("TokenType", "JWT");
        JsonObject res = Net.postJson(XSTS_URL, body.toString(), null).getAsJsonObject();
        String uhs = res.getAsJsonObject("DisplayClaims").getAsJsonArray("xui")
                .get(0).getAsJsonObject().get("uhs").getAsString();
        String xuid = res.getAsJsonObject("DisplayClaims").getAsJsonArray("xui")
                .get(0).getAsJsonObject().has("xid")
                ? res.getAsJsonObject("DisplayClaims").getAsJsonArray("xui")
                .get(0).getAsJsonObject().get("xid").getAsString() : "";
        return new String[]{res.get("Token").getAsString(), uhs, xuid};
    }

    private static String minecraftLogin(String xstsToken, String uhs) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("identityToken", "XBL3.0 x=" + uhs + ";" + xstsToken);
        JsonObject res = Net.postJson(MC_LOGIN_URL, body.toString(), null).getAsJsonObject();
        if (!res.has("access_token")) {
            throw new AuthException("Minecraft login was rejected.");
        }
        return res.get("access_token").getAsString();
    }
}
