package io.lumen.launcher.launch;

import io.lumen.launcher.core.Settings;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Weekly playtime goal, daily streaks and badges. Pure logic so it is easy to test. */
public final class PlaytimeGoals {
    public record Goal(long targetSeconds, long doneSeconds, double fraction, boolean met) {
    }

    public record Badge(String id, String title, String description, boolean earned) {
    }

    private PlaytimeGoals() {
    }

    /** Monday 00:00 of the current week in local time, in milliseconds. */
    public static long weekStartMillis() {
        LocalDate monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return monday.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    public static Goal weekly(Settings settings) {
        return weekly(settings, PlaytimeStore.get());
    }

    public static Goal weekly(Settings settings, PlaytimeStore store) {
        int hours = settings == null ? 0 : Math.max(0, Math.min(168, settings.weeklyGoalHours));
        long target = hours * 3600L;
        long done = secondsThisWeek(store, weekStartMillis());
        double fraction = target <= 0 ? 0 : Math.min(1.0, done / (double) target);
        return new Goal(target, done, fraction, target > 0 && done >= target);
    }

    public static long secondsThisWeek(PlaytimeStore store, long weekStart) {
        if (store == null || store.sessions == null) {
            return 0;
        }
        long sum = 0;
        for (PlaytimeStore.Session s : store.sessions) {
            if (s.startedAt >= weekStart) {
                sum += Math.max(0, s.seconds);
            }
        }
        return sum;
    }

    /** Days in a row with play time, ending today (or yesterday when today has none yet). */
    public static int currentStreak(PlaytimeStore store) {
        Set<LocalDate> days = playedDays(store);
        LocalDate day = LocalDate.now();
        if (!days.contains(day)) {
            day = day.minusDays(1);
        }
        int streak = 0;
        while (days.contains(day)) {
            streak++;
            day = day.minusDays(1);
        }
        return streak;
    }

    public static int bestStreak(PlaytimeStore store) {
        TreeSet<LocalDate> days = new TreeSet<>(playedDays(store));
        int best = 0;
        int run = 0;
        LocalDate previous = null;
        for (LocalDate day : days) {
            run = previous != null && previous.plusDays(1).equals(day) ? run + 1 : 1;
            best = Math.max(best, run);
            previous = day;
        }
        return best;
    }

    public static boolean playedToday(PlaytimeStore store) {
        return playedDays(store).contains(LocalDate.now());
    }

    private static Set<LocalDate> playedDays(PlaytimeStore store) {
        Set<LocalDate> days = new HashSet<>();
        if (store == null || store.sessions == null) {
            return days;
        }
        ZoneId zone = ZoneId.systemDefault();
        for (PlaytimeStore.Session s : store.sessions) {
            if (s.seconds > 0) {
                days.add(Instant.ofEpochMilli(s.startedAt).atZone(zone).toLocalDate());
            }
        }
        return days;
    }

    public static List<Badge> badges(Settings settings, PlaytimeStore store) {
        long total = store == null ? 0 : store.totalSeconds();
        int best = bestStreak(store);
        boolean goalMet = weekly(settings, store).met();
        boolean anySession = store != null && store.sessions != null && !store.sessions.isEmpty();
        List<Badge> out = new ArrayList<>();
        out.add(new Badge("first", "First Steps", "Play Minecraft once through Lumen.", anySession));
        out.add(new Badge("total-1h", "Warming Up", "Play for 1 hour in total.", total >= 3600));
        out.add(new Badge("total-10h", "Regular", "Play for 10 hours in total.", total >= 10 * 3600));
        out.add(new Badge("total-50h", "Devoted", "Play for 50 hours in total.", total >= 50 * 3600));
        out.add(new Badge("goal", "Goal Getter", "Reach your weekly goal.", goalMet));
        out.add(new Badge("streak-3", "On a Roll", "Play 3 days in a row.", best >= 3));
        out.add(new Badge("streak-7", "Week Streak", "Play 7 days in a row.", best >= 7));
        out.add(new Badge("streak-30", "Unstoppable", "Play 30 days in a row.", best >= 30));
        return out;
    }
}
