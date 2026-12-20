package io.lumen.launcher.social;

import com.google.gson.JsonObject;
import io.lumen.launcher.core.Json;
import io.lumen.launcher.core.Logs;
import io.lumen.launcher.core.Settings;

import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** Minimal Discord Rich Presence client over the local IPC pipe. Optional and silent on failure. */
public final class DiscordRpc {
    private RandomAccessFile pipe;
    private String clientId;
    private boolean connected;
    private long startTime = System.currentTimeMillis() / 1000;
    private String lastState = "";
    private static DiscordRpc instance;

    public static synchronized DiscordRpc get() {
        if (instance == null) {
            instance = new DiscordRpc();
        }
        return instance;
    }

    public synchronized void update(String details, String state) {
        Settings s = Settings.get();
        if (!s.discordEnabled || s.discordClientId == null || s.discordClientId.isBlank()) {
            close();
            return;
        }
        String key = details + "|" + state;
        if (key.equals(lastState) && connected) {
            return;
        }
        try {
            if (!connected || !s.discordClientId.equals(clientId)) {
                connect(s.discordClientId);
            }
            JsonObject activity = new JsonObject();
            activity.addProperty("details", clip(details));
            activity.addProperty("state", clip(state));
            JsonObject timestamps = new JsonObject();
            timestamps.addProperty("start", startTime);
            activity.add("timestamps", timestamps);
            JsonObject assets = new JsonObject();
            assets.addProperty("large_image", "lumen");
            assets.addProperty("large_text", "Lumen Launcher");
            activity.add("assets", assets);
            JsonObject args = new JsonObject();
            args.addProperty("pid", ProcessHandle.current().pid());
            args.add("activity", activity);
            JsonObject payload = new JsonObject();
            payload.addProperty("cmd", "SET_ACTIVITY");
            payload.add("args", args);
            payload.addProperty("nonce", java.util.UUID.randomUUID().toString());
            send(1, payload);
            lastState = key;
        } catch (Exception e) {
            Logs.get().debug("Discord RPC unavailable: {}", e.toString());
            close();
        }
    }

    private void connect(String id) throws Exception {
        close();
        Exception last = null;
        for (int i = 0; i < 10; i++) {
            try {
                pipe = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
                JsonObject handshake = new JsonObject();
                handshake.addProperty("v", 1);
                handshake.addProperty("client_id", id);
                send(0, handshake);
                clientId = id;
                connected = true;
                startTime = System.currentTimeMillis() / 1000;
                return;
            } catch (Exception e) {
                last = e;
            }
        }
        throw last == null ? new Exception("Discord is not running") : last;
    }

    private synchronized void send(int op, JsonObject data) throws Exception {
        if (pipe == null) {
            return;
        }
        byte[] json = Json.GSON.toJson(data).getBytes(StandardCharsets.UTF_8);
        ByteBuffer buf = ByteBuffer.allocate(8 + json.length).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(op);
        buf.putInt(json.length);
        buf.put(json);
        pipe.write(buf.array());
        pipe.getFD().sync();
    }

    public synchronized void close() {
        connected = false;
        lastState = "";
        if (pipe != null) {
            try {
                pipe.close();
            } catch (Exception ignored) {
            }
            pipe = null;
        }
    }

    private static String clip(String text) {
        if (text == null) {
            return "";
        }
        return text.length() > 128 ? text.substring(0, 125) + "..." : text;
    }
}
