package io.lumen.launcher.content;

import io.lumen.launcher.core.Fs;
import io.lumen.launcher.profiles.Profile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Screenshot gallery support. */
public final class Screenshots {
    public record Shot(Path file, String name, long size, long takenAt) {
    }

    private Screenshots() {
    }

    public static List<Shot> list(Profile profile) {
        if (profile == null || !Files.isDirectory(profile.screenshotsDir())) {
            return List.of();
        }
        List<Shot> shots = new ArrayList<>();
        try (var files = Files.list(profile.screenshotsDir())) {
            for (Path p : files.filter(Files::isRegularFile).toList()) {
                String lower = p.getFileName().toString().toLowerCase();
                if (!(lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg"))) {
                    continue;
                }
                shots.add(new Shot(p, p.getFileName().toString(), Fs.sizeOf(p),
                        p.toFile().lastModified()));
            }
        } catch (Exception ignored) {
        }
        shots.sort(Comparator.comparingLong(Shot::takenAt).reversed());
        return shots;
    }

    public static void delete(Shot shot) {
        Fs.deleteIfExists(shot.file());
    }

    public static void copyTo(Shot shot, Path folder) {
        try {
            Files.copy(shot.file(), folder.resolve(shot.name()),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ignored) {
        }
    }
}
