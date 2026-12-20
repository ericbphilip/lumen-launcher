package io.lumen.launcher.launch;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Json;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.profiles.Profile;
import io.lumen.launcher.profiles.ProfileStore;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Playtime totals and recent sessions for the stats page. */
public final class PlaytimeStore {
    public Map<String, Long> totals = new LinkedHashMap<>();
    public List<Session> sessions = new ArrayList<>();

    public static class Session {
        public String profileId;
        public String profileName;
        public String versionId;
        public long startedAt;
        public long seconds;
    }

    private static PlaytimeStore instance;

    public static synchronized PlaytimeStore get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    private static PlaytimeStore load() {
        try {
            Path file = Dirs.playtimeFile();
            if (Files.exists(file)) {
                PlaytimeStore store = Json.read(file, PlaytimeStore.class);
                if (store != null) {
                    if (store.totals == null) {
                        store.totals = new LinkedHashMap<>();
                    }
                    if (store.sessions == null) {
                        store.sessions = new ArrayList<>();
                    }
                    return store;
                }
            }
        } catch (Exception e) {
            Logs.get().warn("Playtime unreadable: {}", e.toString());
        }
        return new PlaytimeStore();
    }

    public synchronized void record(Profile profile, long seconds, String versionId) {
        if (seconds <= 0) {
            return;
        }
        totals.merge(profile.id, seconds, Long::sum);
        Session s = new Session();
        s.profileId = profile.id;
        s.profileName = profile.name;
        s.versionId = versionId;
        s.startedAt = System.currentTimeMillis() - seconds * 1000L;
        s.seconds = seconds;
        sessions.add(s);
        if (sessions.size() > 400) {
            sessions = new ArrayList<>(sessions.subList(sessions.size() - 400, sessions.size()));
        }
        try {
            Json.write(Dirs.playtimeFile(), this);
        } catch (IOException e) {
            Logs.get().warn("Cannot save playtime: {}", e.toString());
        }
        Profile live = ProfileStore.get().byId(profile.id);
        if (live != null) {
            live.playtimeSeconds = totals.getOrDefault(profile.id, live.playtimeSeconds);
            live.lastPlayed = System.currentTimeMillis();
            ProfileStore.get().save();
        }
    }

    public long totalSeconds() {
        return totals.values().stream().mapToLong(Long::longValue).sum();
    }

    public long secondsLast7Days() {
        long cut = System.currentTimeMillis() - 7L * 24 * 3600 * 1000;
        return sessions.stream().filter(s -> s.startedAt >= cut).mapToLong(s -> s.seconds).sum();
    }

    /** Last 14 days, oldest first, for the chart. */
    public long[] dailySeconds(int days) {
        long[] out = new long[days];
        long dayMs = 24L * 3600 * 1000;
        long today = System.currentTimeMillis();
        for (Session s : sessions) {
            long diff = (today - s.startedAt) / dayMs;
            if (diff >= 0 && diff < days) {
                out[days - 1 - (int) diff] += s.seconds;
            }
        }
        return out;
    }
}
