package io.lumen.launcher.content;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.lumen.launcher.core.Json;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Minecraft Server List Ping (1.7+). No third party library. */
public final class ServerPing {
    public record Result(boolean online, String motd, int players, int max, String version,
                         String favicon, long latencyMs, String error) {
    }

    private ServerPing() {
    }

    public static Result ping(String address, int timeoutMs) {
        String host = address;
        int port = 25565;
        if (address.contains(":") && !address.startsWith("[")) {
            String[] parts = address.split(":", 2);
            host = parts[0];
            try {
                port = Integer.parseInt(parts[1]);
            } catch (NumberFormatException ignored) {
            }
        }
        long start = System.currentTimeMillis();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            socket.setSoTimeout(timeoutMs);
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            DataInputStream in = new DataInputStream(socket.getInputStream());

            writePacket(out, handshake(host, port));
            writePacket(out, new byte[]{0x00});
            out.flush();

            int length = readVarInt(in);
            if (length <= 0 || length > 1_000_000) {
                return fail("Bad packet length");
            }
            byte[] body = in.readNBytes(length);
            DataInputStream packet = new DataInputStream(new java.io.ByteArrayInputStream(body));
            readVarInt(packet);
            String json = readString(packet);
            JsonObject obj = Json.GSON.fromJson(json, JsonObject.class);
            int players = 0;
            int max = 0;
            if (obj.has("players")) {
                JsonObject p = obj.getAsJsonObject("players");
                players = intOf(p, "online");
                max = intOf(p, "max");
            }
            String version = obj.has("version") && obj.getAsJsonObject("version").has("name")
                    ? obj.getAsJsonObject("version").get("name").getAsString() : "";
            String motd = motd(obj.get("description"));
            String favicon = obj.has("favicon") ? obj.get("favicon").getAsString() : "";
            return new Result(true, motd, players, max, version, favicon,
                    System.currentTimeMillis() - start, "");
        } catch (Exception e) {
            return new Result(false, "", 0, 0, "", "", System.currentTimeMillis() - start,
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    private static Result fail(String message) {
        return new Result(false, "", 0, 0, "", "", 0, message);
    }

    private static int intOf(JsonObject obj, String key) {
        try {
            return obj.has(key) ? obj.get(key).getAsInt() : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    public static String motd(JsonElement description) {
        if (description == null) {
            return "";
        }
        if (description.isJsonPrimitive()) {
            return strip(description.getAsString());
        }
        StringBuilder sb = new StringBuilder();
        JsonObject o = description.getAsJsonObject();
        if (o.has("text")) {
            sb.append(o.get("text").getAsString());
        }
        if (o.has("extra")) {
            for (JsonElement e : o.getAsJsonArray("extra")) {
                sb.append(motd(e));
            }
        }
        return strip(sb.toString()).trim();
    }

    private static String strip(String s) {
        return s.replaceAll("§.", "");
    }

    private static byte[] handshake(String host, int port) {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        try {
            writeVarInt(out, 0x00);
            writeVarInt(out, -1);
            writeString(out, host);
            out.writeShort(port);
            writeVarInt(out, 1);
        } catch (Exception ignored) {
        }
        return bytes.toByteArray();
    }

    private static void writePacket(DataOutputStream out, byte[] payload) throws Exception {
        writeVarInt(out, payload.length);
        out.write(payload);
    }

    private static void writeVarInt(DataOutputStream out, int value) throws Exception {
        int v = value;
        while (true) {
            int b = v & 0x7F;
            v >>>= 7;
            if (v != 0) {
                out.write(b | 0x80);
            } else {
                out.write(b);
                return;
            }
        }
    }

    private static int readVarInt(DataInputStream in) throws Exception {
        int value = 0;
        int shift = 0;
        while (true) {
            int b = in.readUnsignedByte();
            value |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                return value;
            }
            shift += 7;
            if (shift > 35) {
                throw new java.io.IOException("VarInt too big");
            }
        }
    }

    private static void writeString(DataOutputStream out, String value) throws Exception {
        byte[] b = value.getBytes(StandardCharsets.UTF_8);
        writeVarInt(out, b.length);
        out.write(b);
    }

    private static String readString(DataInputStream in) throws Exception {
        int len = readVarInt(in);
        if (len < 0 || len > 1_000_000) {
            throw new java.io.IOException("Bad string length");
        }
        return new String(in.readNBytes(len), StandardCharsets.UTF_8);
    }
}
