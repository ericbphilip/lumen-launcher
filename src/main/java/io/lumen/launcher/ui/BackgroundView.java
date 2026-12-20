package io.lumen.launcher.ui;

import io.lumen.launcher.core.Settings;
import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Image, animated GIF or looping video behind the UI, with dim, blur and slideshow. */
public class BackgroundView extends StackPane {
    private final ImageView image = new ImageView();
    private final Rectangle scrim = new Rectangle();
    private MediaView mediaView;
    private MediaPlayer mediaPlayer;
    private Timeline slideshow;
    private Timeline fade;
    private List<Path> slides = new ArrayList<>();
    private int slideIndex = 0;
    private Path currentSource;

    public BackgroundView() {
        image.setPreserveRatio(false);
        image.setSmooth(true);
        getChildren().add(image);
        scrim.setFill(Color.BLACK);
        getChildren().add(scrim);
        image.fitWidthProperty().bind(widthProperty());
        image.fitHeightProperty().bind(heightProperty());
        scrim.widthProperty().bind(widthProperty());
        scrim.heightProperty().bind(heightProperty());
        setPickOnBounds(true);
    }

    public void apply(Path source, Path slideshowFolder) {
        Settings s = Settings.get();
        scrim.setOpacity(clamp(s.backgroundDim));
        if (s.backgroundBlur > 0.1) {
            image.setEffect(new GaussianBlur(s.backgroundBlur));
        } else {
            image.setEffect(null);
        }
        if (source != null && source.equals(currentSource) && slideshow == null) {
            return;
        }
        currentSource = source;
        stopSlideshow();
        slides.clear();
        if (slideshowFolder != null && Files.isDirectory(slideshowFolder)) {
            try (var list = Files.list(slideshowFolder)) {
                list.filter(Files::isRegularFile).filter(BackgroundView::isImage)
                        .sorted().forEach(slides::add);
            } catch (Exception ignored) {
            }
            if (!slides.isEmpty()) {
                slideIndex = 0;
                fadeTo(slides.get(0), true);
                startSlideshow(Math.max(5, s.slideshowSeconds));
                return;
            }
        }
        if (source != null && Files.isRegularFile(source)) {
            if (isVideo(source)) {
                playVideo(source);
                return;
            }
            if (isImage(source)) {
                fadeTo(source, true);
                return;
            }
        }
        playVideo(null);
        image.setImage(null);
        scrim.setOpacity(clamp(s.backgroundDim));
    }

    private void startSlideshow(int seconds) {
        slideshow = new Timeline(new KeyFrame(Duration.seconds(seconds), e -> {
            if (slides.isEmpty()) {
                return;
            }
            slideIndex = (slideIndex + 1) % slides.size();
            fadeTo(slides.get(slideIndex), false);
        }));
        slideshow.setCycleCount(Timeline.INDEFINITE);
        slideshow.play();
    }

    private void stopSlideshow() {
        if (slideshow != null) {
            slideshow.stop();
            slideshow = null;
        }
    }

    private void fadeTo(Path file, boolean immediate) {
        playVideo(null);
        Image next = load(file, 1600);
        if (next == null) {
            return;
        }
        if (immediate || !Settings.get().animations) {
            image.setImage(next);
            return;
        }
        if (fade != null) {
            fade.stop();
        }
        fade = new Timeline(new KeyFrame(Duration.millis(420), e -> {
            image.setImage(next);
            image.setOpacity(1);
        }));
        image.setOpacity(0.25);
        fade.play();
    }

    private void playVideo(Path file) {
        if (mediaPlayer != null) {
            mediaPlayer.stop();
            mediaPlayer.dispose();
            mediaPlayer = null;
        }
        if (mediaView != null) {
            getChildren().remove(mediaView);
            mediaView = null;
        }
        if (file == null) {
            return;
        }
        try {
            Media media = new Media(file.toUri().toString());
            mediaPlayer = new MediaPlayer(media);
            mediaPlayer.setCycleCount(MediaPlayer.INDEFINITE);
            mediaPlayer.setMute(true);
            mediaView = new MediaView(mediaPlayer);
            mediaView.setPreserveRatio(false);
            mediaView.fitWidthProperty().bind(widthProperty());
            mediaView.fitHeightProperty().bind(heightProperty());
            getChildren().add(0, mediaView);
            mediaPlayer.play();
        } catch (Exception ignored) {
            mediaPlayer = null;
        }
    }

    private Image load(Path file, double width) {
        try {
            return new Image(file.toUri().toString(), width, 0, true, true, false);
        } catch (Exception e) {
            return null;
        }
    }

    public void dispose() {
        stopSlideshow();
        playVideo(null);
        image.setImage(null);
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(0.95, v));
    }

    public static boolean isImage(Path p) {
        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
        return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".gif")
                || n.endsWith(".bmp") || n.endsWith(".webp");
    }

    public static boolean isVideo(Path p) {
        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
        return n.endsWith(".mp4") || n.endsWith(".m4v") || n.endsWith(".mov");
    }
}
