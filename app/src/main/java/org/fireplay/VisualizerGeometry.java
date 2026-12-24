package org.fireplay;

/** Shared physical pixel geometry for the Party perimeter and safe center. */
public final class VisualizerGeometry {
    private VisualizerGeometry() {}
    public static int partyRing(int width, int height) {
        return Math.round(Math.max(0, Math.min(width, height)) * .10f);
    }
    /** Four disjoint, pixel-aligned bands; never fill or clip a center hole. */
    public static void partyEdges(int width, int height, int[] edges) {
        int t = partyRing(width, height);
        int[] values = {0, 0, width, t, 0, height-t, width, height,
            0, t, t, height-t, width-t, t, width, height-t};
        System.arraycopy(values, 0, edges, 0, 16);
    }
    public static float partyBeatDepth(float thickness,float pulse) {
        return thickness*(.60f+.40f*Math.max(0f,Math.min(1f,pulse)));
    }
    public static float partySideWidth(float thickness,float level) {
        return thickness*(.18f+.82f*Math.max(0f,Math.min(1f,level)));
    }
    /** Stylus follows the actual groove while preserving fixed arm length. */
    public static void vinylStylus(float cx, float cy, float pivotX, float pivotY,
            float radius, float armLength, float progress, float[] tip) {
        float dx = pivotX-cx, dy = pivotY-cy;
        float distance = (float)Math.hypot(dx,dy);
        if (distance <= 0) { tip[0] = cx; tip[1] = cy; return; }
        float groove = radius*(.94f-.42f*Math.max(0f,Math.min(1f,progress)));
        float along = (distance*distance+groove*groove-armLength*armLength)/(2f*distance);
        float cross = (float)Math.sqrt(Math.max(0f,groove*groove-along*along));
        tip[0] = cx + dx/distance*along - dy/distance*cross;
        tip[1] = cy + dy/distance*along + dx/distance*cross;
    }
    public static int partyCover(int width, int height) {
        return Math.max(0, Math.min(Math.round(width * .34f), Math.round(height * .43f)));
    }
}
