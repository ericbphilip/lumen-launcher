package io.lumen.launcher.model;

/** One entry of the Mojang version manifest. */
public class VersionSummary {
    public String id;
    public String type;
    public String url;
    public String time;
    public String releaseTime;
    public String sha1;
    public int complianceLevel;

    public boolean isRelease() {
        return "release".equals(type);
    }

    public String typeLabel() {
        return switch (type == null ? "" : type) {
            case "release" -> "Release";
            case "snapshot" -> "Snapshot";
            case "old_beta" -> "Beta";
            case "old_alpha" -> "Alpha";
            default -> type;
        };
    }
}
