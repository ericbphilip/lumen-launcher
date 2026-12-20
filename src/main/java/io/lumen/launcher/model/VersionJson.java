package io.lumen.launcher.model;

import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Version JSON (vanilla and loader profiles). Only the fields a launcher needs. */
public class VersionJson {
    public String id;
    public String type;
    public String mainClass;
    public String inheritsFrom;
    public String jar;
    public String assets;
    public AssetIndex assetIndex;
    public ClientDownloads downloads;
    public List<Library> libraries = new ArrayList<>();
    public Arguments arguments;
    public String minecraftArguments;
    public JavaVersion javaVersion;
    public Logging logging;
    public String releaseTime;

    public static class AssetIndex {
        public String id;
        public String url;
        public String sha1;
        public long size;
        public long totalSize;
    }

    public static class ClientDownloads {
        public Artifact client;
        public Artifact client_mappings;
        public Artifact server;
    }

    public static class Artifact {
        public String path;
        public String url;
        public String sha1;
        public long size;

        public Paths paths() {
            return new Paths(this);
        }
    }

    public record Paths(Artifact artifact) {
    }

    public static class Library {
        public String name;
        public LibraryDownloads downloads;
        public Map<String, String> natives;
        public List<Rule> rules;
        public Extract extract;
        public String url;
        // Fabric and Quilt profiles put the checksum and size at the top level.
        public String sha1;
        public long size;
    }

    public static class LibraryDownloads {
        public Artifact artifact;
        public Map<String, Artifact> classifiers;
    }

    public static class Extract {
        public List<String> exclude;
    }

    public static class Arguments {
        // Items are either plain strings or objects with rules and a value (string or array).
        public List<JsonElement> game;
        public List<JsonElement> jvm;
    }

    public static class Rule {
        public String action;
        public Os os;
        public Map<String, Boolean> features;
    }

    public static class Os {
        public String name;
        public String arch;
        public String version;
    }

    public static class JavaVersion {
        public String component;
        public int majorVersion = 8;
    }

    public static class Logging {
        public LoggingClient client;
    }

    public static class LoggingClient {
        public String argument;
        public LoggingFile file;
        public String type;
    }

    public static class LoggingFile {
        public String id;
        public String sha1;
        public long size;
        public String url;
    }

    /** Maven coordinates to a jar path: group/artifact/version/artifact-version[-classifier].jar */
    public static String mavenPath(String name) {
        String[] parts = name.split(":");
        if (parts.length < 3) {
            return name;
        }
        String group = parts[0].replace('.', '/');
        String artifact = parts[1];
        String version = parts[2];
        String classifier = parts.length > 3 ? "-" + parts[3] : "";
        return group + "/" + artifact + "/" + version + "/" + artifact + "-" + version + classifier + ".jar";
    }
}
