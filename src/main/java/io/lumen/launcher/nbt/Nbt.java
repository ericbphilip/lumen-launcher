package io.lumen.launcher.nbt;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** Very small NBT reader for level.dat (name, gamemode, last played, version). */
public final class Nbt {
    private final DataInputStream in;

    private Nbt(InputStream in) {
        this.in = new DataInputStream(in);
    }

    public static Map<String, Object> readLevel(InputStream raw) throws IOException {
        try (InputStream gz = new GZIPInputStream(raw)) {
            Nbt nbt = new Nbt(gz);
            int type = nbt.in.readUnsignedByte();
            if (type != 10) {
                throw new IOException("level.dat does not start with a compound");
            }
            nbt.in.readUTF();
            return nbt.compound();
        }
    }

    private Map<String, Object> compound() throws IOException {
        Map<String, Object> map = new HashMap<>();
        while (true) {
            int type = in.readUnsignedByte();
            if (type == 0) {
                return map;
            }
            String name = in.readUTF();
            map.put(name, value(type));
        }
    }

    private Object value(int type) throws IOException {
        switch (type) {
            case 1 -> {
                return in.readByte();
            }
            case 2 -> {
                return in.readShort();
            }
            case 3 -> {
                return in.readInt();
            }
            case 4 -> {
                return in.readLong();
            }
            case 5 -> {
                return in.readFloat();
            }
            case 6 -> {
                return in.readDouble();
            }
            case 7 -> {
                int len = in.readInt();
                byte[] b = new byte[len];
                in.readFully(b);
                return b;
            }
            case 8 -> {
                return in.readUTF();
            }
            case 9 -> {
                int itemType = in.readUnsignedByte();
                int len = in.readInt();
                java.util.List<Object> list = new java.util.ArrayList<>(Math.max(0, Math.min(len, 4096)));
                for (int i = 0; i < len; i++) {
                    list.add(value(itemType));
                }
                return list;
            }
            case 10 -> {
                return compound();
            }
            case 11 -> {
                int len = in.readInt();
                int[] arr = new int[Math.max(0, Math.min(len, 100_000))];
                for (int i = 0; i < arr.length; i++) {
                    arr[i] = in.readInt();
                }
                return arr;
            }
            case 12 -> {
                int len = in.readInt();
                long[] arr = new long[Math.max(0, Math.min(len, 100_000))];
                for (int i = 0; i < arr.length; i++) {
                    arr[i] = in.readLong();
                }
                return arr;
            }
            default -> throw new IOException("Unknown NBT tag " + type);
        }
    }

    public static Map<String, Object> readBytes(byte[] data) throws IOException {
        return readLevel(new ByteArrayInputStream(data));
    }

    public static String string(Map<String, Object> map, String key, String fallback) {
        Object v = map.get(key);
        return v instanceof String s ? s : fallback;
    }

    public static long number(Map<String, Object> map, String key, long fallback) {
        Object v = map.get(key);
        return v instanceof Number n ? n.longValue() : fallback;
    }
}
