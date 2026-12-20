package io.lumen.launcher.ui;

import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.stage.Stage;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * The Lumen logo. One source picture, exported at several sizes so Windows and JavaFX
 * always pick a sharp copy for the taskbar, the title bar, dialogs and the tray.
 */
public final class AppIcon {
    private static final int[] SIZES = {16, 24, 32, 48, 64, 128, 256, 512};
    private static List<Image> images;

    private AppIcon() {
    }

    public static synchronized List<Image> images() {
        if (images == null) {
            List<Image> list = new ArrayList<>();
            for (int size : SIZES) {
                var url = AppIcon.class.getResource("/icons/icon-" + size + ".png");
                if (url != null) {
                    list.add(new Image(url.toExternalForm(), size, size, true, true));
                }
            }
            images = List.copyOf(list);
        }
        return images;
    }

    /** Window and taskbar icon. Safe to call on any stage, including dialogs. */
    public static void apply(Stage stage) {
        if (stage == null) {
            return;
        }
        List<Image> icons = images();
        if (!icons.isEmpty()) {
            stage.getIcons().setAll(icons);
        }
    }

    /** Small logo for the title bar. Uses the smallest loaded copy that is not smaller than size. */
    public static ImageView view(double size) {
        ImageView view = new ImageView();
        for (Image image : images()) {
            view.setImage(image);
            if (image.getWidth() >= size) {
                break;
            }
        }
        view.setFitWidth(size);
        view.setFitHeight(size);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        return view;
    }

    /** AWT copy for the system tray, which does not use JavaFX images. */
    public static java.awt.Image awtImage() {
        try (InputStream in = AppIcon.class.getResourceAsStream("/icons/icon-64.png")) {
            return in == null ? null : javax.imageio.ImageIO.read(in);
        } catch (Exception e) {
            return null;
        }
    }
}
