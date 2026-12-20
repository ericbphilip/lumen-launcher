package io.lumen.launcher.model;

/** One launcher account: offline or Microsoft. */
public class Account {
    public String id;
    public String username;
    public String type = "offline"; // offline | microsoft
    public String uuid;
    public String model = "classic"; // classic | slim
    public String skinPath = "";
    public String accessToken = "";
    public String refreshToken = "";
    public long tokenExpiresAt = 0;
    public String xuid = "";
    public String addedAt = "";

    public boolean isOffline() {
        return "offline".equals(type);
    }

    public String uuidUndashed() {
        return uuid == null ? "" : uuid.replace("-", "");
    }

    public String label() {
        return username + (isOffline() ? " (offline)" : "");
    }
}
