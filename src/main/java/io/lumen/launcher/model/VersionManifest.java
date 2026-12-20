package io.lumen.launcher.model;

import java.util.ArrayList;
import java.util.List;

/** Wrapper for the version manifest file. */
public class VersionManifest {
    public Latest latest = new Latest();
    public List<VersionSummary> versions = new ArrayList<>();

    public static class Latest {
        public String release;
        public String snapshot;
    }
}
