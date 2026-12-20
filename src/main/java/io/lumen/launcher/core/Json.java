package io.lumen.launcher.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Small JSON helper around Gson with atomic file writes. */
public final class Json {
    public static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .serializeNulls()
            .create();

    private Json() {
    }

    public static <T> T read(Path path, Class<T> type) throws IOException {
        try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return GSON.fromJson(r, type);
        }
    }

    public static JsonElement readTree(Path path) throws IOException {
        try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r);
        }
    }

    public static JsonElement readTree(String text) {
        return JsonParser.parseString(text);
    }

    public static void write(Path path, Object value) throws IOException {
        Fs.atomicWrite(path, GSON.toJson(value).getBytes(StandardCharsets.UTF_8));
    }

    public static void writeIfAbsent(Path path, Object value) throws IOException {
        if (!Files.exists(path)) {
            write(path, value);
        }
    }

    public static void write(Path path, JsonElement value) throws IOException {
        Fs.atomicWrite(path, GSON.toJson(value).getBytes(StandardCharsets.UTF_8));
    }
}
