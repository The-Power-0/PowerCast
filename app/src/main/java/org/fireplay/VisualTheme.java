package org.fireplay;

/** Pure color math shared by the Android UI and JVM regression tests. */
public final class VisualTheme {
    private VisualTheme() {}
    public static final int FALLBACK = 0xff200c16;

    /**
     * Pick an artwork-inspired accent from populated RGB bins, favoring
     * distinct colors over noise. If the art is monochrome, vary its shade.
     */
    public static int[] palette(int[] pixels) {
        int dominant = ArtworkPalette.dominant(pixels);
        int[] bins = new int[4096];
        int[] reds = new int[4096], greens = new int[4096], blues = new int[4096];
        int count = 0;
        for (int p : pixels) {
            if ((p >>> 24) < 128) continue;
            int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
            int k = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
            bins[k]++; reds[k] += r; greens[k] += g; blues[k] += b; count++;
        }
        int accent = mix(dominant, 0xff080e24, 0.55);
        double score = 0;
        for (int k = 0; k < bins.length; k++) {
            if (bins[k] < Math.max(2, count / 100)) continue;
            int candidate = rgb(reds[k] / bins[k], greens[k] / bins[k], blues[k] / bins[k]);
            double distance = distance(dominant, candidate);
            if (distance < 55) continue;
            double candidateScore = distance * Math.sqrt(bins[k]);
            if (candidateScore > score) {
                score = candidateScore;
                accent = candidate;
            }
        }
        return new int[] {dominant, accent};
    }

    /** Palette grade: accessible white text on every background stop. */
    public static int grade(int color, int brightness, int saturation) {
        int adjusted = vivid(color, 100, saturation);
        // White contrast >= 5.8:1 also leaves headroom for secondary labels.
        while (luminance(adjusted) > 0.13) adjusted = mix(adjusted, 0xff000000, 0.08);
        return mix(0xff000000, adjusted, Math.max(0, Math.min(100, brightness)) / 100.0);
    }

    /** Full-color visualization only; not suitable behind unprotected text. */
    public static int vivid(int color, int brightness, int saturation) {
        double scale = Math.max(0, Math.min(100, brightness)) / 100.0;
        double chroma = Math.max(0, Math.min(150, saturation)) / 100.0;
        int gray = (int)Math.round(0.2126 * channel(color, 16) +
                0.7152 * channel(color, 8) + 0.0722 * channel(color, 0));
        int adjusted = rgb(
                (int)Math.round(gray + (channel(color, 16) - gray) * chroma),
                (int)Math.round(gray + (channel(color, 8) - gray) * chroma),
                (int)Math.round(gray + (channel(color, 0) - gray) * chroma));
        return mix(0xff000000, adjusted, scale);
    }

    public static int mix(int a, int b, double amount) {
        double t = Math.max(0, Math.min(1, amount));
        return rgb((int)Math.round(channel(a, 16) * (1 - t) + channel(b, 16) * t),
                (int)Math.round(channel(a, 8) * (1 - t) + channel(b, 8) * t),
                (int)Math.round(channel(a, 0) * (1 - t) + channel(b, 0) * t));
    }

    public static double luminance(int color) {
        return 0.2126 * linear(channel(color, 16)) +
            0.7152 * linear(channel(color, 8)) + 0.0722 * linear(channel(color, 0));
    }

    private static double linear(int value) {
        double x = value / 255.0;
        return x <= 0.04045 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4);
    }
    private static double distance(int a, int b) {
        int r = channel(a, 16) - channel(b, 16), g = channel(a, 8) - channel(b, 8),
            bdiff = channel(a, 0) - channel(b, 0);
        return Math.sqrt(r * r + g * g + bdiff * bdiff);
    }
    private static int channel(int c, int shift) { return (c >> shift) & 255; }
    private static int clamp(int n) { return Math.max(0, Math.min(255, n)); }
    private static int rgb(int r, int g, int b) {
        return 0xff000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }
}
