package org.fireplay;

/** Shared physical pixel geometry for the Party perimeter and safe center. */
public final class VisualizerGeometry {
    private VisualizerGeometry() {}
    public static int partyRing(int width, int height) {
        return Math.round(Math.max(0, Math.min(width, height)) * .15f);
    }
    /** Four disjoint, pixel-aligned bands; never fill or clip a center hole. */
    public static void partyEdges(int width, int height, int[] edges) {
        int t = partyRing(width, height);
        int[] values = {0, 0, width, t, 0, height-t, width, height,
            0, t, t, height-t, width-t, t, width, height-t};
        System.arraycopy(values, 0, edges, 0, 16);
    }
    public static float partyBeatDepth(float thickness,float pulse) {
        return thickness*(.38f+.36f*unit(pulse));
    }
    public static float partySideWidth(float thickness,float level) {
        return thickness*(.35f+.65f*unit(level));
    }
    public static float partyBase(float thickness) { return thickness*.35f; }

    /** HDMI boxes average physical edge pixels. Never let a live rail
     * collapse into a hairline; keep the inner edge safely outside the art. */
    public static float goveeRailDepth(float thickness,float pulse){
        return thickness*(.55f+.45f*unit(pulse));
    }
    public static float goveeSideDepth(float thickness,float level){
        return thickness*(.44f+.56f*unit(level));
    }
    public static float goveeSlotHeight(float slot,float level){
        return slot*(.68f+.20f*unit(level));
    }
    public static float goveeSpectrumBaseline(float height,float thickness){
        return height-thickness-height*.018f;
    }
    /** Neighbor-weighted profile with no interpolation overshoot. All 24 bands
     * stay independent, but adjacent points naturally join into a fluid wave. */
    public static float partyProfileWidth(float thickness,float[] levels,int index) {
        if(levels.length==0)return partyBase(thickness);
        int i=Math.max(0,Math.min(levels.length-1,index));
        float level=.70f*unit(levels[i])+.15f*unit(levels[Math.max(0,i-1)])
            +.15f*unit(levels[Math.min(levels.length-1,i+1)]);
        return partySideWidth(thickness,level);
    }
    private static float unit(float value){
        return Float.isFinite(value)?Math.max(0f,Math.min(1f,value)):0f;
    }

    public static int partyHorizontalInset(int width,int height) {
        return Math.max(partyRing(width,height),Math.round(width*.105f));
    }
    public static int partyVerticalInset(int width,int height) {
        return Math.max(partyRing(width,height),Math.round(height*.095f));
    }
    /** Reserve a distinct lower spectrum stage, independent of the bass rail. */
    public static int partyBottomInset(int width,int height){
        return Math.max(partyRing(width,height),Math.round(height*.30f));
    }
    public static int partyGap(int innerWidth){return Math.max(0,Math.round(innerWidth*.058f));}
    public static float partyTitleSize(int innerWidth,int innerHeight) {
        return Math.max(0,Math.min(innerWidth*.076f,innerHeight*.132f));
    }
    public static float partyArtistSize(int innerWidth,int innerHeight) {
        return Math.max(0,Math.min(innerWidth*.035f,innerHeight*.069f));
    }
    public static float partyAlbumSize(int innerWidth,int innerHeight) {
        return Math.max(0,Math.min(innerWidth*.024f,innerHeight*.047f));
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
        return Math.max(0, Math.min(Math.round(width * .43f), Math.round(height * .86f)));
    }
}
