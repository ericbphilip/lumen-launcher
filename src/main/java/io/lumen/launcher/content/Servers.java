package io.lumen.launcher.content;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Json;
import io.lumen.launcher.core.Logs;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Saved multiplayer servers with last ping data. */
public final class Servers {
    public static class Server {
        public String id = java.util.UUID.randomUUID().toString().substring(0, 8);
        public String name = "New server";
        public String address = "";
        public String group = "";
        public boolean favorite = false;
        public String motd = "";
        public int players = 0;
        public int max = 0;
        public String version = "";
        public String favicon = "";
        public long latency = 0;
        public boolean online = false;
        public long lastPinged = 0;
    }

    public List<Server> servers = new ArrayList<>();
    private static Servers instance;

    public static synchronized Servers get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    private static Servers load() {
        Servers store = new Servers();
        try {
            if (Files.exists(Dirs.serversFile())) {
                Servers loaded = Json.read(Dirs.serversFile(), Servers.class);
                if (loaded != null) {
                    store = loaded;
                }
            }
        } catch (Exception e) {
            Logs.get().warn("Servers unreadable: {}", e.toString());
        }
        if (store.servers == null) {
            store.servers = new ArrayList<>();
        }
        return store;
    }

    public synchronized void save() {
        try {
            Json.write(Dirs.serversFile(), this);
        } catch (IOException e) {
            Logs.get().warn("Cannot save servers", e.toString());
        }
    }

    public Server add(String name, String address) {
        Server s = new Server();
        s.name = name;
        s.address = address;
        servers.add(s);
        save();
        return s;
    }

    public void remove(Server s) {
        servers.remove(s);
        save();
    }

    public void updatePing(Server s, ServerPing.Result r) {
        s.online = r.online();
        s.motd = r.motd();
        s.players = r.players();
        s.max = r.max();
        s.version = r.version();
        s.favicon = r.favicon();
        s.latency = r.latencyMs();
        s.lastPinged = System.currentTimeMillis();
        save();
    }

    public List<Server> sorted() {
        List<Server> copy = new ArrayList<>(servers);
        copy.sort(Comparator.comparing((Server s) -> !s.favorite).thenComparing(s -> s.name.toLowerCase()));
        return copy;
    }

    public List<Server> recent(int count) {
        List<Server> copy = new ArrayList<>(servers);
        copy.sort(Comparator.comparingLong((Server s) -> s.lastPinged).reversed());
        return copy.subList(0, Math.min(count, copy.size()));
    }
}
