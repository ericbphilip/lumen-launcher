package io.lumen.launcher.ui;

import io.lumen.launcher.core.Settings;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Slider;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.nio.file.Path;
import java.util.List;

/** Playlist, transport controls and the music folder. */
public class MusicPage extends VBox implements Refreshable {
    private final MainView app;
    private final ListView<String> tracks = new ListView<>();
    private final Label now = Ui.label("Nothing playing", "subtitle");
    private final Label status = Ui.label("", "muted", "small");
    private final Slider volume = new Slider(0, 1, 0.45);
    private final ComboBox<String> repeat = new ComboBox<>();
    private final ComboBox<String> start = new ComboBox<>();

    public MusicPage(MainView app) {
        super(10);
        this.app = app;
        repeat.getItems().addAll("Repeat the whole list", "Repeat one song", "No repeat");
        repeat.getSelectionModel().select(repeatIndex(MusicPlayer.get().repeat()));
        repeat.setOnAction(e -> {
            MusicPlayer.get().setRepeat(repeatValue(repeat.getSelectionModel().getSelectedIndex()));
            Settings.get().save();
        });
        volume.setValue(MusicPlayer.get().volume());
        volume.valueProperty().addListener((o, a, b) -> MusicPlayer.get().setVolume(b.doubleValue()));
        start.getItems().addAll("Play when the launcher opens", "Start paused (I press Play)", "Do not play");
        start.getSelectionModel().select(startIndex(MusicPlayer.startMode(Settings.get())));
        start.setOnAction(e -> {
            Settings.get().musicStart = startValue(start.getSelectionModel().getSelectedIndex());
            Settings.get().musicEnabled = !"off".equals(Settings.get().musicStart);
            Settings.get().save();
            MusicPlayer.get().applyStartMode();
            updateStatus();
        });

        Button play = Ui.button("Play", FontAwesomeSolid.PLAY, () -> {
            if (MusicPlayer.get().playlist().isEmpty()) {
                Ui.toast("The playlist is empty. Use Add files first.");
                return;
            }
            MusicPlayer.get().toggle();
            updateStatus();
        });
        Button prev = Ui.iconButton(FontAwesomeSolid.STEP_BACKWARD, "Previous", () -> {
            MusicPlayer.get().previous();
            updateStatus();
        });
        Button next = Ui.iconButton(FontAwesomeSolid.STEP_FORWARD, "Next", () -> {
            MusicPlayer.get().next();
            updateStatus();
        });
        Button shuffle = Ui.iconButton(FontAwesomeSolid.RANDOM, "Shuffle", () -> {
            MusicPlayer.get().setShuffle(!MusicPlayer.get().shuffle());
            Settings.get().save();
            updateStatus();
        });
        Button addFiles = Ui.button("Add files", FontAwesomeSolid.PLUS, this::addFiles);
        Button addFolder = Ui.button("Add folder", FontAwesomeSolid.FOLDER_OPEN, this::addFolder);
        Button remove = Ui.iconButton(FontAwesomeSolid.TRASH, "Remove selected", this::removeSelected);
        Button clear = Ui.button("Clear", FontAwesomeSolid.BAN, () -> {
            if (MusicPlayer.get().playlist().isEmpty()) {
                return;
            }
            Ui.confirm("Clear playlist", "Remove all tracks from the list? Your music files stay on disk.", () -> {
                for (int i = MusicPlayer.get().playlist().size() - 1; i >= 0; i--) {
                    MusicPlayer.get().remove(i);
                }
                rebuild();
            });
        });

        HBox transport = Ui.row(8, play, prev, next, shuffle,
                Ui.label("Repeat", "muted", "small"), repeat,
                Ui.label("Volume", "muted", "small"), volume,
                Ui.spacer());
        HBox actions = Ui.row(8, addFiles, addFolder, remove, clear, status);
        HBox startRow = Ui.row(8, Ui.label("When the launcher opens", "muted", "small"), start);
        VBox.setVgrow(tracks, Priority.ALWAYS);
        getChildren().addAll(Ui.card(Ui.label("Now playing", "muted", "section-head"), now, transport, startRow),
                actions, tracks);
        tracks.getSelectionModel().selectedIndexProperty().addListener((o, a, b) -> {
            if (b != null && b.intValue() >= 0) {
                MusicPlayer.get().playIndex(b.intValue(), true);
                updateStatus();
            }
        });
        refresh();
    }

    @Override
    public void refresh() {
        rebuild();
        volume.setValue(MusicPlayer.get().volume());
        repeat.getSelectionModel().select(repeatIndex(MusicPlayer.get().repeat()));
        start.getSelectionModel().select(startIndex(MusicPlayer.startMode(Settings.get())));
    }

    private static int startIndex(String value) {
        return switch (value == null ? "auto" : value) {
            case "manual" -> 1;
            case "off" -> 2;
            default -> 0;
        };
    }

    private static String startValue(int index) {
        return switch (index) {
            case 1 -> "manual";
            case 2 -> "off";
            default -> "auto";
        };
    }

    private static int repeatIndex(String value) {
        return switch (value == null ? "all" : value) {
            case "one" -> 1;
            case "none" -> 2;
            default -> 0;
        };
    }

    private static String repeatValue(int index) {
        return switch (index) {
            case 1 -> "one";
            case 2 -> "none";
            default -> "all";
        };
    }

    private void rebuild() {
        List<Path> list = MusicPlayer.get().playlist();
        tracks.getItems().setAll(list.stream().map(p -> p.getFileName().toString()).toList());
        now.setText(MusicPlayer.get().nowPlaying().isBlank() ? "Nothing playing" : MusicPlayer.get().nowPlaying());
        updateStatus();
    }

    private void updateStatus() {
        List<Path> list = MusicPlayer.get().playlist();
        status.setText(list.size() + " track" + (list.size() == 1 ? "" : "s")
                + "  ·  " + (MusicPlayer.get().isPlaying() ? "playing" : "paused")
                + "  ·  shuffle " + (MusicPlayer.get().shuffle() ? "on" : "off"));
        now.setText(MusicPlayer.get().nowPlaying().isBlank() ? "Nothing playing" : MusicPlayer.get().nowPlaying());
    }

    private void addFiles() {
        List<Path> selected = Ui.filesChooserOpen(app.stage(), "Add music",
                ".mp3", ".wav", ".m4a", ".aac", ".ogg", ".flac", ".mp4");
        for (Path file : selected) {
            MusicPlayer.get().add(file);
        }
        rebuild();
    }

    private void addFolder() {
        Path folder = Ui.folderChooserOpen(app.stage(), "Choose a music folder");
        if (folder == null) {
            return;
        }
        Settings.get().musicFolder = folder.toString();
        Settings.get().save();
        MusicPlayer.get().add(folder);
        rebuild();
    }

    private void removeSelected() {
        int index = tracks.getSelectionModel().getSelectedIndex();
        if (index < 0) {
            Ui.toast("Pick a track in the list first.");
            return;
        }
        MusicPlayer.get().remove(index);
        rebuild();
    }
}
