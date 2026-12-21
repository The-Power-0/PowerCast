package org.fireplay;

import java.nio.charset.StandardCharsets;

/** Bounded parser for the DMAP TLV fields used by AirPlay audio senders. */
public final class DmapMetadata {
    public final String title, artist, album;
    private DmapMetadata(String title, String artist, String album) {
        this.title = title; this.artist = artist; this.album = album;
    }

    public static DmapMetadata parse(byte[] data) {
        if (data == null || data.length > 256 * 1024) return null;
        String[] fields = new String[3];
        if (!read(data, 0, data.length, 0, fields)) return null;
        if (fields[0] == null && fields[1] == null && fields[2] == null) return null;
        return new DmapMetadata(fields[0], fields[1], fields[2]);
    }

    private static boolean read(byte[] data, int start, int end, int depth, String[] fields) {
        if (depth > 8) return false;
        int i = start;
        while (i < end) {
            if (end - i < 8) return false;
            String key = new String(data, i, 4, StandardCharsets.US_ASCII);
            long length = ((data[i + 4] & 255L) << 24) | ((data[i + 5] & 255L) << 16)
                    | ((data[i + 6] & 255L) << 8) | (data[i + 7] & 255L);
            i += 8;
            if (length > end - i) return false;
            int next = i + (int)length;
            switch (key) {
                case "mlit": case "mlcl": case "mdcl": case "msrv": case "adbs":
                    if (!read(data, i, next, depth + 1, fields)) return false;
                    break;
                case "minm": case "asar": case "asal":
                    int field = key.equals("minm") ? 0 : key.equals("asar") ? 1 : 2;
                    fields[field] = new String(data, i, Math.min((int)length, 4096),
                            StandardCharsets.UTF_8).replace("\u0000", "").trim();
                    break;
                default: break;
            }
            i = next;
        }
        return true;
    }
}
