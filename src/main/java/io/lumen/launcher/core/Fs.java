package io.lumen.launcher.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** File helpers: atomic writes, hashing, zip extraction, formatting. */
public final class Fs {
    private Fs() {
    }

    public static Path ensureDir(Path dir) throws IOException {
        return Files.createDirectories(dir);
    }

    public static void atomicWrite(Path target, byte[] data) throws IOException {
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp" + System.nanoTime());
        Files.write(tmp, data);
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static void writeText(Path target, String text) throws IOException {
        atomicWrite(target, text.getBytes(StandardCharsets.UTF_8));
    }

    public static String readText(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    public static String sha1(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean verify(Path file, String expectedSha1, long expectedSize) {
        if (expectedSha1 == null || expectedSha1.isEmpty()) {
            return Files.exists(file);
        }
        try {
            if (!Files.exists(file)) {
                return false;
            }
            if (expectedSize > 0 && Files.size(file) != expectedSize) {
                return false;
            }
            return expectedSha1.equalsIgnoreCase(sha1(file));
        } catch (IOException e) {
            return false;
        }
    }

    public static void deleteTree(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(path)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        }
    }

    public static void copyTree(Path src, Path dst) throws IOException {
        if (!Files.isDirectory(src)) {
            Files.createDirectories(dst.getParent());
            Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
            return;
        }
        try (Stream<Path> walk = Files.walk(src)) {
            for (Path p : walk.toList()) {
                Path target = dst.resolve(src.relativize(p).toString());
                if (Files.isDirectory(p)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    public static void moveTree(Path src, Path dst) throws IOException {
        Files.createDirectories(dst);
        try (Stream<Path> walk = Files.walk(src)) {
            for (Path p : walk.sorted().toList()) {
                Path target = dst.resolve(src.relativize(p).toString());
                if (!src.equals(p)) {
                    if (Files.isDirectory(p)) {
                        Files.createDirectories(target);
                    } else {
                        Files.createDirectories(target.getParent());
                        Files.move(p, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        }
    }

    public static long sizeOf(Path path) {
        if (!Files.exists(path)) {
            return 0;
        }
        if (Files.isRegularFile(path)) {
            try {
                return Files.size(path);
            } catch (IOException e) {
                return 0;
            }
        }
        try (Stream<Path> walk = Files.walk(path)) {
            return walk.filter(Files::isRegularFile).mapToLong(p -> {
                try {
                    return Files.size(p);
                } catch (IOException e) {
                    return 0;
                }
            }).sum();
        } catch (IOException e) {
            return 0;
        }
    }

    public static void unzip(Path zip, Path dest, Predicate<String> nameFilter) throws IOException {
        Files.createDirectories(dest);
        Path normalizedDest = dest.toAbsolutePath().normalize();
        try (ZipFile zf = new ZipFile(zip.toFile())) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String name = e.getName();
                if (e.isDirectory() || (nameFilter != null && !nameFilter.test(name))) {
                    continue;
                }
                Path out = normalizedDest.resolve(name).normalize();
                if (!out.startsWith(normalizedDest)) {
                    continue;
                }
                Files.createDirectories(out.getParent());
                try (InputStream in = zf.getInputStream(e); OutputStream os = Files.newOutputStream(out)) {
                    in.transferTo(os);
                }
            }
        }
    }

    public static String humanBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        String[] units = {"KB", "MB", "GB", "TB"};
        double value = bytes;
        int unit = -1;
        while (value >= 1024 && unit < units.length - 1) {
            value /= 1024;
            unit++;
        }
        return String.format(Locale.ROOT, "%.1f %s", value, units[unit]);
    }

    public static String humanTime(long seconds) {
        if (seconds < 60) {
            return seconds + "s";
        }
        long m = seconds / 60;
        long s = seconds % 60;
        if (m < 60) {
            return m + "m " + s + "s";
        }
        long h = m / 60;
        return h + "h " + (m % 60) + "m";
    }

    public static String humanPlaytime(long seconds) {
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        if (h > 0) {
            return h + "h " + m + "m";
        }
        if (m > 0) {
            return m + "m";
        }
        return seconds + "s";
    }

    public static String safeName(String input) {
        String clean = input == null ? "" : input.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        if (clean.isEmpty()) {
            clean = "unnamed";
        }
        return clean.length() > 64 ? clean.substring(0, 64) : clean;
    }

    public static String slug(String input) {
        return safeName(input).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-")
                .replaceAll("^-+|-+$", "");
    }

    public static void deleteIfExists(Path p) {
        try {
            Files.deleteIfExists(p);
        } catch (IOException ignored) {
        }
    }

    /** Copy directory contents into a zip file. */
    public static void zipDir(Path dir, Path zipFile) throws IOException {
        Files.createDirectories(zipFile.getParent());
        try (var zos = new java.util.zip.ZipOutputStream(Files.newOutputStream(zipFile))) {
            Path root = dir.toAbsolutePath();
            try (Stream<Path> walk = Files.walk(root)) {
                for (Path p : walk.filter(Files::isRegularFile).toList()) {
                    String rel = root.relativize(p.toAbsolutePath()).toString().replace('\\', '/');
                    zos.putNextEntry(new ZipEntry(rel));
                    Files.copy(p, zos);
                    zos.closeEntry();
                }
            }
        }
    }

    public static void walkFiles(Path dir, java.util.function.Consumer<Path> consumer) {
        if (dir == null || !Files.isDirectory(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.filter(Files::isRegularFile).forEach(consumer);
        } catch (IOException ignored) {
        }
    }

    public static long fileCount(Path dir) {
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(Files::isRegularFile).count();
        } catch (IOException e) {
            return 0;
        }
    }

    public static void touch(Path file) {
        try {
            Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
        } catch (IOException ignored) {
        }
    }

    public static String readFirstLines(Path file, int maxLines) {
        if (!Files.exists(file)) {
            return "";
        }
        try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
            return lines.limit(maxLines).reduce("", (a, b) -> a + b + "\n");
        } catch (IOException e) {
            return "";
        }
    }

    public static java.util.List<Path> list(Path dir, String suffix) {
        if (dir == null || !Files.isDirectory(dir)) {
            return java.util.List.of();
        }
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(Files::isRegularFile)
                    .filter(p -> suffix == null || p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(suffix))
                    .sorted().toList();
        } catch (IOException e) {
            return java.util.List.of();
        }
    }

    static boolean isZip(Path p) {
        try (InputStream in = Files.newInputStream(p)) {
            byte[] b = in.readNBytes(4);
            return b.length == 4 && b[0] == 'P' && b[1] == 'K';
        } catch (IOException e) {
            return false;
        }
    }
}
