package io.lumen.launcher.launch;

import io.lumen.launcher.core.Settings;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

class PlaytimeGoalsTest {
    private static final long DAY = 24L * 3600 * 1000;

    private static PlaytimeStore storeWith(long... sessions) {
        PlaytimeStore store = new PlaytimeStore();
        long now = System.currentTimeMillis();
        for (long entry : sessions) {
            PlaytimeStore.Session s = new PlaytimeStore.Session();
            s.seconds = entry & 0xFFFFF;          // low bits = seconds
            s.startedAt = now - (entry >> 20) * DAY; // high bits = days ago
            store.sessions.add(s);
            store.totals.merge("test", s.seconds, Long::sum);
        }
        return store;
    }

    private static long entry(int daysAgo, long seconds) {
        return ((long) daysAgo << 20) | seconds;
    }

    @Test
    void weekStartsOnMonday() {
        LocalDate monday = Instant.ofEpochMilli(PlaytimeGoals.weekStartMillis())
                .atZone(ZoneId.systemDefault()).toLocalDate();
        assertEquals(DayOfWeek.MONDAY, monday.getDayOfWeek());
        assertTrue(PlaytimeGoals.weekStartMillis() <= System.currentTimeMillis());
    }

    @Test
    void weeklyGoalProgressAndMet() {
        PlaytimeStore store = storeWith(entry(0, 1800));
        Settings settings = new Settings();
        settings.weeklyGoalHours = 1;
        PlaytimeGoals.Goal half = PlaytimeGoals.weekly(settings, store);
        assertEquals(3600, half.targetSeconds());
        assertEquals(1800, half.doneSeconds());
        assertEquals(0.5, half.fraction(), 0.001);
        assertFalse(half.met());

        store.sessions.add(session(0, 1800));
        PlaytimeGoals.Goal full = PlaytimeGoals.weekly(settings, store);
        assertEquals(3600, full.doneSeconds());
        assertTrue(full.met());

        settings.weeklyGoalHours = 0;
        PlaytimeGoals.Goal none = PlaytimeGoals.weekly(settings, store);
        assertFalse(none.met());
        assertEquals(0, none.fraction(), 0.001);
    }

    private static PlaytimeStore.Session session(int daysAgo, long seconds) {
        PlaytimeStore.Session s = new PlaytimeStore.Session();
        s.seconds = seconds;
        s.startedAt = System.currentTimeMillis() - daysAgo * DAY;
        return s;
    }

    @Test
    void streakCountsDaysInARow() {
        PlaytimeStore store = storeWith(entry(0, 600));
        store.sessions.add(session(1, 600));
        store.sessions.add(session(2, 600));
        assertEquals(3, PlaytimeGoals.currentStreak(store));
        assertEquals(3, PlaytimeGoals.bestStreak(store));
        assertTrue(PlaytimeGoals.playedToday(store));

        // A gap breaks the current streak but keeps the best one.
        PlaytimeStore gap = storeWith(entry(0, 600));
        gap.sessions.add(session(3, 600));
        gap.sessions.add(session(4, 600));
        assertEquals(1, PlaytimeGoals.currentStreak(gap));
        assertEquals(2, PlaytimeGoals.bestStreak(gap));

        assertEquals(0, PlaytimeGoals.currentStreak(new PlaytimeStore()));
    }

    @Test
    void badgesEarnOverTime() {
        Settings settings = new Settings();
        settings.weeklyGoalHours = 1;
        PlaytimeStore empty = new PlaytimeStore();
        assertTrue(PlaytimeGoals.badges(settings, empty).stream().noneMatch(PlaytimeGoals.Badge::earned));

        PlaytimeStore store = storeWith(entry(0, 3600));
        var badges = PlaytimeGoals.badges(settings, store);
        assertEquals(8, badges.size());
        assertTrue(badge(badges, "first").earned());
        assertTrue(badge(badges, "total-1h").earned());
        assertTrue(badge(badges, "goal").earned());
        assertFalse(badge(badges, "streak-3").earned());
        assertFalse(badge(badges, "total-50h").earned());
    }

    private static PlaytimeGoals.Badge badge(java.util.List<PlaytimeGoals.Badge> list, String id) {
        return list.stream().filter(b -> b.id().equals(id)).findFirst().orElseThrow();
    }
}
