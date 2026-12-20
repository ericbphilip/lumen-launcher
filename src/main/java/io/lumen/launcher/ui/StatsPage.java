package io.lumen.launcher.ui;

import io.lumen.launcher.core.Fs;
import io.lumen.launcher.core.Settings;
import io.lumen.launcher.launch.PlaytimeGoals;
import io.lumen.launcher.launch.PlaytimeStore;
import io.lumen.launcher.profiles.Profile;
import io.lumen.launcher.profiles.ProfileStore;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

/** Playtime totals, weekly goal, streak, badges, a 14 day chart and recent sessions. */
public class StatsPage extends VBox implements Refreshable {
    /** Labels shown in the goal picker and the hours next to them. 0 means no goal. */
    static final String[] GOAL_LABELS = {
            "No goal", "1 hour a week", "2 hours a week", "3 hours a week", "5 hours a week",
            "7 hours a week", "10 hours a week", "15 hours a week", "20 hours a week"};
    static final int[] GOAL_HOURS = {0, 1, 2, 3, 5, 7, 10, 15, 20};

    private final VBox content = new VBox(14);

    public StatsPage(MainView app) {
        super(10);
        Scroll: {
            getChildren().add(Ui.scroll(content));
        }
        VBox.setVgrow(getChildren().get(0), Priority.ALWAYS);
        refresh();
    }

    @Override
    public void refresh() {
        content.getChildren().clear();
        PlaytimeStore store = PlaytimeStore.get();
        HBox cards = new HBox(12,
                stat("TOTAL PLAYTIME", Fs.humanPlaytime(store.totalSeconds()), "in the launcher"),
                stat("LAST 7 DAYS", Fs.humanPlaytime(store.secondsLast7Days()), "recent play"),
                stat("SESSIONS", String.valueOf(store.sessions.size()), "recorded"),
                stat("PROFILES", String.valueOf(ProfileStore.get().profiles.size()), "instances"));
        for (var node : cards.getChildren()) {
            HBox.setHgrow(node, Priority.ALWAYS);
        }
        HBox goals = new HBox(12, goalCard(), streakCard());
        for (var node : goals.getChildren()) {
            HBox.setHgrow(node, Priority.ALWAYS);
        }
        content.getChildren().addAll(cards, goals, Ui.card(Ui.label("Last 14 days", "muted", "section-head"), chart()),
                badgesCard(), profileCard(), sessionsCard());
    }

    private VBox stat(String title, String value, String note) {
        VBox box = Ui.card(Ui.label(title, "muted", "tiny"), Ui.label(value, "h1"),
                Ui.label(note, "muted", "small"));
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    private VBox goalCard() {
        Settings s = Settings.get();
        PlaytimeGoals.Goal goal = PlaytimeGoals.weekly(s);
        ComboBox<String> picker = new ComboBox<>();
        picker.getItems().addAll(GOAL_LABELS);
        int index = 0;
        for (int i = 0; i < GOAL_HOURS.length; i++) {
            if (GOAL_HOURS[i] == s.weeklyGoalHours) {
                index = i;
                break;
            }
        }
        picker.getSelectionModel().select(index);
        picker.setOnAction(e -> {
            int i = picker.getSelectionModel().getSelectedIndex();
            if (i < 0) {
                return;
            }
            s.weeklyGoalHours = GOAL_HOURS[i];
            s.save();
            refresh();
        });
        ProgressBar bar = new ProgressBar(goal.fraction());
        bar.setMaxWidth(Double.MAX_VALUE);
        String text;
        if (goal.targetSeconds() <= 0) {
            text = "Pick a weekly goal to track your progress.";
        } else if (goal.met()) {
            text = "Goal reached: " + Fs.humanPlaytime(goal.doneSeconds()) + " of "
                    + Fs.humanPlaytime(goal.targetSeconds()) + " this week.";
        } else {
            text = Fs.humanPlaytime(goal.doneSeconds()) + " of " + Fs.humanPlaytime(goal.targetSeconds())
                    + " this week · " + Fs.humanPlaytime(goal.targetSeconds() - goal.doneSeconds()) + " left.";
        }
        VBox box = Ui.card(Ui.label("Weekly goal", "muted", "section-head"), picker, bar,
                Ui.label(text, "small"), Ui.label("The week starts on Monday.", "muted", "small"));
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    private VBox streakCard() {
        PlaytimeStore store = PlaytimeStore.get();
        int current = PlaytimeGoals.currentStreak(store);
        int best = PlaytimeGoals.bestStreak(store);
        String message;
        if (PlaytimeGoals.playedToday(store)) {
            message = "You played today. Come back tomorrow to keep it.";
        } else if (current > 0) {
            message = "Play today to keep your streak.";
        } else {
            message = "Play a game today to start a streak.";
        }
        VBox box = Ui.card(Ui.label("Streak", "muted", "section-head"),
                Ui.label(current + (current == 1 ? " day" : " days"), "h1"),
                Ui.label(message, "small"),
                Ui.label("Best streak: " + best + (best == 1 ? " day" : " days"), "muted", "small"));
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    private VBox badgesCard() {
        List<PlaytimeGoals.Badge> badges = PlaytimeGoals.badges(Settings.get(), PlaytimeStore.get());
        long earned = badges.stream().filter(PlaytimeGoals.Badge::earned).count();
        VBox card = Ui.card(Ui.row(8, Ui.label("Badges", "muted", "section-head"),
                Ui.label(earned + " of " + badges.size() + " earned", "muted", "small")));
        FlowPane grid = new FlowPane(8, 8);
        for (PlaytimeGoals.Badge badge : badges) {
            HBox chip = new HBox(7);
            chip.setAlignment(Pos.CENTER_LEFT);
            chip.setPadding(new Insets(7, 11, 7, 11));
            chip.setStyle("-fx-background-radius: 10px;");
            chip.getStyleClass().add(badge.earned() ? "card-2" : "badge-locked");
            if (badge.earned()) {
                chip.getChildren().addAll(Ui.icon(FontAwesomeSolid.MEDAL, 13), Ui.label(badge.title(), "small"));
            } else {
                chip.getChildren().addAll(Ui.icon(FontAwesomeSolid.LOCK, 11),
                        Ui.label(badge.title(), "muted", "small"));
            }
            Tooltip.install(chip, new Tooltip(badge.earned()
                    ? badge.description() + " (earned)" : badge.description() + " (locked)"));
            grid.getChildren().add(chip);
        }
        card.getChildren().add(grid);
        return card;
    }

    private HBox chart() {
        long[] days = PlaytimeStore.get().dailySeconds(14);
        long max = 1;
        for (long v : days) {
            max = Math.max(max, v);
        }
        HBox bars = new HBox(6);
        bars.setAlignment(Pos.BOTTOM_LEFT);
        bars.setMinHeight(140);
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("d MMM");
        for (int i = 0; i < days.length; i++) {
            double height = 12 + 110.0 * days[i] / max;
            Rectangle bar = new Rectangle(22, height);
            bar.setArcWidth(6);
            bar.setArcHeight(6);
            bar.setFill(Color.web(days[i] > 0 ? "#e5a23c" : "#3a3428"));
            java.time.LocalDate date = java.time.LocalDate.now().minusDays(days.length - 1 - i);
            Tooltip.install(bar, new Tooltip(fmt.format(date) + ": " + Fs.humanPlaytime(days[i])));
            VBox column = new VBox(4, bar);
            column.setAlignment(Pos.BOTTOM_CENTER);
            column.setMinWidth(22);
            HBox.setHgrow(column, Priority.ALWAYS);
            bars.getChildren().add(column);
        }
        Region pad = new Region();
        HBox.setHgrow(pad, Priority.ALWAYS);
        bars.getChildren().add(pad);
        return bars;
    }

    private VBox profileCard() {
        VBox card = Ui.card(Ui.label("Per profile", "muted", "section-head"));
        List<Profile> profiles = ProfileStore.get().sorted("playtime");
        for (Profile p : profiles) {
            Label name = Ui.label(p.name, "small");
            Label time = Ui.label(Fs.humanPlaytime(p.playtimeSeconds), "small");
            HBox row = new HBox(10, name, Ui.spacer(), time);
            row.setAlignment(Pos.CENTER_LEFT);
            card.getChildren().add(row);
        }
        if (profiles.isEmpty()) {
            card.getChildren().add(Ui.label("No profiles yet.", "muted", "small"));
        }
        return card;
    }

    private VBox sessionsCard() {
        VBox card = Ui.card(Ui.label("Recent sessions", "muted", "section-head"));
        List<PlaytimeStore.Session> sessions = PlaytimeStore.get().sessions.stream()
                .sorted(Comparator.comparingLong((PlaytimeStore.Session s) -> s.startedAt).reversed())
                .limit(10).toList();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("d MMM HH:mm").withZone(ZoneId.systemDefault());
        for (PlaytimeStore.Session s : sessions) {
            HBox row = new HBox(10,
                    Ui.label(s.profileName == null ? "?" : s.profileName, "small"),
                    Ui.label("Minecraft " + (s.versionId == null ? "?" : s.versionId), "muted", "small"),
                    Ui.spacer(),
                    Ui.label(Fs.humanPlaytime(s.seconds), "small"),
                    Ui.label(fmt.format(Instant.ofEpochMilli(s.startedAt)), "muted", "small"));
            row.setAlignment(Pos.CENTER_LEFT);
            card.getChildren().add(row);
        }
        if (sessions.isEmpty()) {
            card.getChildren().add(Ui.label("No sessions yet. Play once to fill this page.",
                    "muted", "small"));
        }
        return card;
    }
}
