package io.lumen.launcher.core;

import com.google.gson.JsonElement;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/** Shared HTTP client. Short timeouts so the UI never waits on a dead network. */
public final class Net {
    public static final String USER_AGENT = "LumenLauncher/1.0 (Minecraft Java launcher)";

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final AtomicBoolean online = new AtomicBoolean(true);
    private static final AtomicLong lastCheck = new AtomicLong(0);
    private static final List<Consumer<Boolean>> listeners = new CopyOnWriteArrayList<>();

    private Net() {
    }

    public static HttpClient client() {
        return CLIENT;
    }

    public static boolean isOnline() {
        return online.get();
    }

    public static long lastCheckMillis() {
        return lastCheck.get();
    }

    public static void addStatusListener(Consumer<Boolean> listener) {
        listeners.add(listener);
    }

    public static void setOnline(boolean value) {
        boolean changed = online.getAndSet(value) != value;
        lastCheck.set(System.currentTimeMillis());
        if (changed) {
            Logs.get().info("Network status: {}", value ? "online" : "offline");
            for (Consumer<Boolean> l : listeners) {
                try {
                    l.accept(value);
                } catch (Exception ignored) {
                }
            }
        }
    }

    public static HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", USER_AGENT);
    }

    public static String getString(String url) throws IOException, InterruptedException {
        return getString(url, 20);
    }

    public static String getString(String url, int timeoutSeconds) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("User-Agent", USER_AGENT)
                .GET().build();
        HttpResponse<String> res = CLIENT.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() >= 400) {
            setOnline(false);
            throw new IOException("HTTP " + res.statusCode() + " for " + url);
        }
        setOnline(true);
        return res.body();
    }

    public static byte[] getBytes(String url, int timeoutSeconds) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("User-Agent", USER_AGENT)
                .GET().build();
        HttpResponse<byte[]> res = CLIENT.send(req, HttpResponse.BodyHandlers.ofByteArray());
        if (res.statusCode() >= 400) {
            setOnline(false);
            throw new IOException("HTTP " + res.statusCode() + " for " + url);
        }
        setOnline(true);
        return res.body();
    }

    public static JsonElement getJson(String url) throws IOException, InterruptedException {
        return Json.readTree(getString(url));
    }

    public static JsonElement getJson(String url, int timeoutSeconds) throws IOException, InterruptedException {
        return Json.readTree(getString(url, timeoutSeconds));
    }

    public static JsonElement postJson(String url, String body, Map<String, String> headers)
            throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", USER_AGENT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        if (headers != null) {
            headers.forEach(b::header);
        }
        HttpResponse<String> res = CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() >= 400) {
            setOnline(false);
            throw new IOException("HTTP " + res.statusCode() + ": " + abbreviate(res.body()));
        }
        setOnline(true);
        return Json.readTree(res.body());
    }

    public static JsonElement postForm(String url, Map<String, String> form) throws IOException, InterruptedException {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : form.entrySet()) {
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(java.net.URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8))
                    .append('=')
                    .append(java.net.URLEncoder.encode(e.getValue() == null ? "" : e.getValue(),
                            StandardCharsets.UTF_8));
        }
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", USER_AGENT)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(sb.toString()))
                .build();
        HttpResponse<String> res = CLIENT.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() >= 400) {
            setOnline(false);
            throw new IOException("HTTP " + res.statusCode() + ": " + abbreviate(res.body()));
        }
        setOnline(true);
        return Json.readTree(res.body());
    }

    public static String abbreviate(String text) {
        if (text == null) {
            return "";
        }
        return text.length() > 300 ? text.substring(0, 300) + "..." : text;
    }
}
