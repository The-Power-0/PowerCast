package org.fireplay;

import java.nio.charset.StandardCharsets;
import java.net.InetAddress;
import java.util.Locale;
import java.util.UUID;

/** Pure validation and retry policy, independent of Android and network I/O. */
public final class ReceiverPolicy {
    private ReceiverPolicy() {}

    public static String defaultName(String pi) {
        return "PowerCast-" + UUID.fromString(pi).toString().substring(0, 4).toUpperCase(Locale.ROOT);
    }

    // RAOP adds 12 MAC digits and '@' to the 63-byte DNS-SD label.
    public static String customName(String name) {
        if (name == null) return null;
        String value = name.trim();
        if (value.isEmpty() || value.getBytes(StandardCharsets.UTF_8).length > 50) return null;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isISOControl(c) || Character.isSurrogate(c) || c == '.' || c == '\\') return null;
        }
        return value;
    }

    public static long retryMillis(int failures) {
        return Math.min(60000L, 2000L << Math.max(0, Math.min(failures - 1, 5)));
    }

    public static boolean validDacp(String id, String token) {
        return id != null && token != null && id.matches("[0-9A-Fa-f]{1,16}")
            && token.matches("[0-9]{1,20}");
    }

    public static boolean matchesPeer(InetAddress peer, InetAddress[] advertised, int port) {
        if (peer == null || advertised == null || port < 1 || port > 65535
            || peer.getAddress().length != 4 || peer.isAnyLocalAddress()
            || peer.isLoopbackAddress() || peer.isMulticastAddress()) return false;
        for (InetAddress address : advertised) if (peer.equals(address)) return true;
        return false;
    }

    public static String dacpService(String id) {
        return "iTunes_Ctrl_" + id;
    }

    public static boolean validCommand(String command) {
        return "playpause".equals(command) || "play".equals(command) || "pause".equals(command)
            || "nextitem".equals(command) || "previtem".equals(command);
    }
}
