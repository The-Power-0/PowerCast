package org.fireplay;

/** Shared physical pixel geometry for the Party perimeter and safe center. */
public final class VisualizerGeometry {
    private VisualizerGeometry() {}
    public static int partyRing(int width, int height) {
        return Math.round(Math.max(0, Math.min(width, height)) * .14f);
    }
    public static int partyCover(int width, int height) {
        return Math.max(0, Math.min(Math.round(width * .34f), Math.round(height * .43f)));
    }
}
