package io.lumen.launcher.ui;

import io.lumen.launcher.core.Dirs;
import io.lumen.launcher.core.Fs;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.core.Settings;
import javafx.application.Platform;
import javafx.scene.media.AudioSpectrumListener;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.util.Duration;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Launcher playlist. JavaFX Media plays mp3, wav, aac/m4a and mp4 audio natively.
 * OGG/WEBM are converted with ffmpeg when it is available, otherwise skipped with a message.
 */
public final class MusicPlayer {
    private static MusicPlayer instance;
    private final List<Path> playlist = new ArrayList<>();
    private final float[] spectrum = new float[64];
    private MediaPlayer player;
    private int index = -1;
    private double volume = 0.45;
    private boolean shuffle;
    private String repeat = "all";
    private boolean fading;
    private double savedVolume = -1;
    private Consumer<String> trackListener = s -> {
    };

    private MusicPlayer() {
    }

    public static synchronized MusicPlayer get() {
        if (instance == null) {
            instance = new MusicPlayer();
        }
        return instance;
    }

    public void init() {
        Settings s = Settings.get();
        volume = s.musicVolume;
        shuffle = s.musicShuffle;
        repeat = s.musicRepeat;
        playlist.clear();
        for (String p : s.playlist) {
            Path path = Path.of(p);
            if (Files.exists(path)) {
                playlist.add(path);
            }
        }
        if (playlist.isEmpty() && s.musicFolder != null && !s.musicFolder.isBlank()) {
            playlist.addAll(scan(Path.of(s.musicFolder)));
        }
        String start = startMode(s);
        if (!playlist.isEmpty()) {
            if ("auto".equals(start)) {
                playIndex(0, true);
            } else if ("manual".equals(start)) {
                playIndex(0, false);
            }
        }
    }

    /** "auto" plays at start, "manual" starts paused, "off" does not play. */
    public static String startMode(Settings s) {
        if (s.musicStart != null && !s.musicStart.isBlank()) {
            return s.musicStart;
        }
        return s.musicEnabled ? "auto" : "off";
    }

    /** Follow the saved start choice now: off pauses, auto starts, manual keeps the current state. */
    public void applyStartMode() {
        String start = startMode(Settings.get());
        if ("off".equals(start)) {
            if (isPlaying()) {
                toggle();
            }
        } else if ("auto".equals(start)) {
            if (player == null) {
                if (!playlist.isEmpty()) {
                    playIndex(0, true);
                }
            } else if (!isPlaying()) {
                player.play();
            }
        }
    }

    /** Re-read volume, shuffle and repeat from the saved settings. */
    public void applySettings() {
        Settings s = Settings.get();
        volume = s.musicVolume;
        shuffle = s.musicShuffle;
        repeat = s.musicRepeat;
        if (player != null && !fading) {
            player.setVolume(volume);
        }
    }

    public void setTrackListener(Consumer<String> listener) {
        this.trackListener = listener == null ? s -> {
        } : listener;
    }

    public List<Path> playlist() {
        return playlist;
    }

    public String nowPlaying() {
        return index >= 0 && index < playlist.size() ? playlist.get(index).getFileName().toString() : "";
    }

    public boolean isPlaying() {
        return player != null && player.getStatus() == MediaPlayer.Status.PLAYING;
    }

    public void toggle() {
        if (player == null) {
            if (!playlist.isEmpty()) {
                playIndex(0, true);
            }
            return;
        }
        if (player.getStatus() == MediaPlayer.Status.PLAYING) {
            player.pause();
        } else {
            player.play();
        }
    }

    public void playIndex(int i, boolean autoplay) {
        if (playlist.isEmpty()) {
            return;
        }
        index = ((i % playlist.size()) + playlist.size()) % playlist.size();
        stopPlayer();
        try {
            Media media = new Media(playlist.get(index).toUri().toString());
            player = new MediaPlayer(media);
            player.setVolume(volume);
            player.setAudioSpectrumListener((type, timestamp, magnitudes, phases) -> {
                int n = Math.min(magnitudes.length, spectrum.length);
                for (int k = 0; k < n; k++) {
                    double v = (magnitudes[k] + 60) / 60.0;
                    spectrum[k] = (float) Math.max(0.02, Math.min(1, v));
                }
            });
            player.setOnEndOfMedia(this::onTrackEnd);
            player.setOnError(() -> Logs.get().warn("Music error: {}", player.getError()));
            trackListener.accept(nowPlaying());
            if (autoplay) {
                player.play();
            }
        } catch (Exception e) {
            Logs.get().warn("Cannot play {}: {}", playlist.get(index), e.toString());
        }
    }

    private void onTrackEnd() {
        if ("one".equals(repeat)) {
            playIndex(index, true);
            return;
        }
        next();
    }

    public void next() {
        if (playlist.isEmpty()) {
            return;
        }
        int next;
        if (shuffle) {
            next = (int) (Math.random() * playlist.size());
        } else {
            next = index + 1;
            if (next >= playlist.size()) {
                if ("none".equals(repeat)) {
                    stop();
                    return;
                }
                next = 0;
            }
        }
        playIndex(next, true);
    }

    public void previous() {
        if (playlist.isEmpty()) {
            return;
        }
        playIndex(index - 1, true);
    }

    public void stop() {
        if (player != null) {
            player.stop();
        }
    }

    private void stopPlayer() {
        if (player != null) {
            try {
                player.stop();
                player.dispose();
            } catch (Exception ignored) {
            }
            player = null;
        }
    }

    public void setVolume(double v) {
        volume = Math.max(0, Math.min(1, v));
        if (player != null && !fading) {
            player.setVolume(volume);
        }
        Settings.get().musicVolume = volume;
    }

    public double volume() {
        return volume;
    }

    public void setShuffle(boolean value) {
        shuffle = value;
        Settings.get().musicShuffle = value;
    }

    public boolean shuffle() {
        return shuffle;
    }

    public void setRepeat(String value) {
        repeat = value;
        Settings.get().musicRepeat = value;
    }

    public String repeat() {
        return repeat;
    }

    public float[] spectrum() {
        return spectrum;
    }

    public void add(Path file) {
        if (Files.isDirectory(file)) {
            playlist.addAll(scan(file));
        } else {
            Path converted = convertIfNeeded(file);
            if (converted != null) {
                playlist.add(converted);
            }
        }
        savePlaylist();
        if (index < 0 && !playlist.isEmpty()) {
            playIndex(0, false);
        }
    }

    public List<Path> scan(Path folder) {
        List<Path> found = new ArrayList<>();
        if (folder == null || !Files.isDirectory(folder)) {
            return found;
        }
        try (var list = Files.list(folder)) {
            list.filter(Files::isRegularFile).sorted().forEach(p -> {
                String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                if (n.endsWith(".mp3") || n.endsWith(".wav") || n.endsWith(".aac")
                        || n.endsWith(".m4a") || n.endsWith(".mp4")) {
                    found.add(p);
                } else if (n.endsWith(".ogg") || n.endsWith(".webm") || n.endsWith(".flac")) {
                    Path converted = convertIfNeeded(p);
                    if (converted != null) {
                        found.add(converted);
                    }
                }
            });
        } catch (Exception ignored) {
        }
        return found;
    }

    /**
     * OGG/WEBM/FLAC are not supported by JavaFX Media. Convert to mp3 with ffmpeg if present.
     * Put ffmpeg.exe in the launcher tools folder to enable this.
     */
    private Path convertIfNeeded(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!(name.endsWith(".ogg") || name.endsWith(".webm") || name.endsWith(".flac"))) {
            return file;
        }
        Path ffmpeg = Dirs.of("tools", "ffmpeg.exe");
        if (!Files.isExecutable(ffmpeg)) {
            Ui.toast("OGG/WEBM need ffmpeg.exe in tools/ to play. Skipped: " + file.getFileName());
            return null;
        }
        try {
            Path out = Dirs.cache().resolve("music").resolve(file.getFileName() + ".mp3");
            Files.createDirectories(out.getParent());
            if (Files.exists(out)) {
                return out;
            }
            Process p = new ProcessBuilder(ffmpeg.toString(), "-y", "-i", file.toString(),
                    "-vn", "-c:a", "libmp3lame", "-q:a", "3", out.toString())
                    .redirectErrorStream(true).start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream(),
                    StandardCharsets.UTF_8))) {
                while (reader.readLine() != null) {
                    // drain
                }
            }
            p.waitFor();
            return Files.exists(out) ? out : null;
        } catch (Exception e) {
            Logs.get().warn("Conversion failed: {}", e.toString());
            return null;
        }
    }

    public void remove(int i) {
        if (i >= 0 && i < playlist.size()) {
            playlist.remove(i);
            if (index == i) {
                stopPlayer();
                index = -1;
            }
            savePlaylist();
        }
    }

    public void savePlaylist() {
        Settings s = Settings.get();
        s.playlist = new ArrayList<>();
        for (Path p : playlist) {
            s.playlist.add(p.toString());
        }
        s.save();
    }

    public void fadeOutAndPause(int millis) {
        if (player == null || !Settings.get().fadeMusicOnLaunch) {
            return;
        }
        savedVolume = volume;
        fading = true;
        double start = volume;
        long end = System.currentTimeMillis() + millis;
        Thread t = new Thread(() -> {
            while (System.currentTimeMillis() < end) {
                double frac = (end - System.currentTimeMillis()) / (double) millis;
                double v = start * Math.max(0, frac);
                Platform.runLater(() -> {
                    if (player != null) {
                        player.setVolume(v);
                    }
                });
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    return;
                }
            }
            Platform.runLater(() -> {
                if (player != null) {
                    player.pause();
                    player.setVolume(volume);
                }
                fading = false;
            });
        }, "music-fade");
        t.setDaemon(true);
        t.start();
    }

    public void resumeAfterGame() {
        if (player != null && savedVolume >= 0) {
            savedVolume = -1;
            Platform.runLater(() -> {
                player.setVolume(volume);
                player.play();
            });
        }
    }

    public float[] peaks() {
        return spectrum;
    }

    static List<Path> shuffled(List<Path> in) {
        List<Path> copy = new ArrayList<>(in);
        Collections.shuffle(copy);
        return copy;
    }

    public void seek(double seconds) {
        if (player != null) {
            player.seek(Duration.seconds(seconds));
        }
    }

    static String sizeLabel(Path p) {
        return Fs.humanBytes(Fs.sizeOf(p));
    }
}
