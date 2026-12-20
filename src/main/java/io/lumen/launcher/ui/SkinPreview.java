package io.lumen.launcher.ui;

import io.lumen.launcher.model.Account;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A flat 2D skin preview drawn from the 64x64 skin texture.
 * This is a layered canvas preview, not a real 3D model.
 */
public class SkinPreview extends VBox {
    private final Canvas canvas = new Canvas(150, 260);

    public SkinPreview(Account account) {
        super(6);
        getChildren().addAll(canvas, Ui.label("2D skin preview", "muted", "tiny"));
        setFillWidth(false);
        setAlignment(javafx.geometry.Pos.TOP_CENTER);
        draw(account == null ? null : account.skinPath);
    }

    public void show(Account account) {
        draw(account == null ? null : account.skinPath);
    }

    /** Load a skin image from a path, or null when it is missing or unreadable. */
    public static Image load(String skinPath) {
        if (skinPath == null || skinPath.isBlank()) {
            return null;
        }
        try {
            Path path = Path.of(skinPath);
            if (Files.exists(path)) {
                Image skin = new Image(path.toUri().toString());
                return skin.isError() ? null : skin;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /**
     * Draw just the head (with the hat layer when present) into a square box, for avatars.
     * Returns false when there is no usable skin, so the caller can show initials instead.
     */
    public static boolean drawHead(GraphicsContext g, String skinPath, double size) {
        Image skin = load(skinPath);
        g.clearRect(0, 0, size, size);
        if (skin == null || skin.getWidth() < 64 || skin.getHeight() < 32) {
            return false;
        }
        double pad = size * 0.05;
        double box = size - pad * 2;
        g.setImageSmoothing(false);
        g.drawImage(skin, 8, 8, 8, 8, pad, pad, box, box);
        if (skin.getHeight() >= 64) {
            g.drawImage(skin, 40, 8, 8, 8, pad, pad, box, box);
        }
        return true;
    }

    private void draw(String skinPath) {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());
        Image skin = null;
        if (skinPath != null && !skinPath.isBlank()) {
            try {
                Path path = Path.of(skinPath);
                if (Files.exists(path)) {
                    skin = new Image(path.toUri().toString());
                }
            } catch (Exception ignored) {
            }
        }
        if (skin != null && !skin.isError()) {
            // Head front (8,8,8,8), body front (20,20,8,12), arms and legs.
            g.drawImage(skin, 8, 8, 8, 8, 45, 20, 60, 60);
            g.drawImage(skin, 20, 20, 8, 12, 45, 80, 60, 90);
            g.drawImage(skin, 44, 20, 4, 12, 5, 80, 30, 90);
            g.drawImage(skin, 36, 52, 4, 12, 115, 80, 30, 90);
            g.drawImage(skin, 4, 20, 4, 12, 5, 170, 34, 82);
            g.drawImage(skin, 4, 20, 4, 12, 111, 170, 34, 82);
        } else {
            // No skin file: draw a simple Steve-like avatar.
            g.setFill(Color.web("#C68642"));
            g.fillRoundRect(45, 20, 60, 60, 8, 8);
            g.setFill(Color.web("#2E86AB"));
            g.fillRoundRect(45, 82, 60, 86, 8, 8);
            g.setFill(Color.web("#3A5A78"));
            g.fillRoundRect(10, 84, 30, 80, 8, 8);
            g.fillRoundRect(110, 84, 30, 80, 8, 8);
            g.setFill(Color.web("#20242B"));
            g.fillRoundRect(10, 170, 34, 78, 8, 8);
            g.fillRoundRect(106, 170, 34, 78, 8, 8);
            g.setFill(Color.web("#1B1B22"));
            g.fillRect(57, 42, 10, 6);
            g.fillRect(83, 42, 10, 6);
            g.fillRect(62, 62, 26, 5);
        }
        g.setStroke(Color.web("#e5a23c"));
        g.setLineWidth(2);
        g.strokeRoundRect(45, 20, 60, 60, 8, 8);
    }
}
