package org.fireplay;

/** Quantized RGB histogram, excluding transparent pixels. */
public final class ArtworkPalette {
    private ArtworkPalette() {}
    public static int dominant(int[] pixels) {
        int[] count = new int[4096], red = new int[4096], green = new int[4096], blue = new int[4096];
        int best = -1;
        for (int pixel : pixels) {
            if ((pixel >>> 24) < 128) continue;
            int r = (pixel >>> 16) & 255, g = (pixel >>> 8) & 255, b = pixel & 255;
            int bucket = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
            count[bucket]++; red[bucket] += r; green[bucket] += g; blue[bucket] += b;
            if (best < 0 || count[bucket] > count[best]) best = bucket;
        }
        if (best < 0) return 0xff200c16;
        return 0xff000000 | ((red[best] / count[best]) << 16)
                | ((green[best] / count[best]) << 8) | blue[best] / count[best];
    }
}
