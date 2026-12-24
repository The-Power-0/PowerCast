package org.fireplay;

import java.util.Arrays;

/** Extract a compact, vivid hue palette from the already-decoded artwork
 * thumbnail on the artwork worker. Luminance/neutral backgrounds are ignored. */
public final class PartyPalette {
    private static final int BINS = 24;
    private static final float[] FALLBACK = {205f, 268f, 332f, 22f};
    private PartyPalette() {}

    public static float[] fromPixels(int[] pixels) {
        if (pixels == null || pixels.length == 0) return FALLBACK.clone();
        float[] weights = new float[BINS], sums = new float[BINS];
        int[] populations = new int[BINS];
        for (int pixel : pixels) {
            if ((pixel >>> 24) < 128) continue;
            float r=((pixel>>>16)&255)/255f, g=((pixel>>>8)&255)/255f, b=(pixel&255)/255f;
            float max=Math.max(r,Math.max(g,b)), min=Math.min(r,Math.min(g,b));
            float d=max-min, sat=max>0?d/max:0;
            if (max<.18f || sat<.24f || d<.055f) continue;
            float hue;
            if (max==r) hue=60f*((g-b)/d);
            else if(max==g) hue=60f*((b-r)/d+2f);
            else hue=60f*((r-g)/d+4f);
            hue=wrap(hue);
            int bin=Math.min(BINS-1,(int)(hue/(360f/BINS)));
            float weight=sat*(.35f+.65f*max);
            weights[bin]+=weight; sums[bin]+=hue*weight; populations[bin]++;
        }
        float[] result=new float[4];
        float strongest=0;
        for(float w:weights) strongest=Math.max(strongest,w);
        int n=0;
        // Pick meaningful, separated clusters rather than one hue per band.
        // Ignore tiny color specks, but keep a genuine contrasting accent.
        for(int i=0;i<BINS && n<4;i++){
            int best=-1;
            for(int j=0;j<BINS;j++) if(best<0 || weights[j]>weights[best])best=j;
            float weight=weights[best];
            if(weight<=0 || weight<strongest*.08f)break;
            weights[best]=0;
            if(populations[best]<Math.max(1,pixels.length/120))continue;
            float hue=sums[best]/weight;
            if(separated(result,n,hue,39f))result[n++]=hue;
        }
        if(n==0)return FALLBACK.clone();
        // Monochrome art still needs meaningful chroma movement for HDMI
        // samplers. Preserve the extracted anchor and add harmonious hues.
        float anchor=result[0];
        for(float shift:new float[]{-56f, 57f, 145f, -130f}){
            if(n>=3)break;
            float candidate=wrap(anchor+shift);
            if(separated(result,n,candidate,39f))result[n++]=candidate;
        }
        float[] sorted=Arrays.copyOf(result,n);
        Arrays.sort(sorted);
        return sorted;
    }

    private static boolean separated(float[] colors,int count,float hue,float min) {
        for(int i=0;i<count;i++)if(distance(hue,colors[i])<min)return false;
        return true;
    }
    public static float distance(float a,float b){
        float d=Math.abs(wrap(a)-wrap(b));return Math.min(d,360f-d);
    }
    public static float wrap(float hue){return (hue%360f+360f)%360f;}
    /** Choose an artwork hue for a synchronized top/bottom chromatic pulse.
     * Compare it to the displayed edge hues and the previous pulse. A
     * complementary hue derived from the art is available for monochrome art. */
    public static float beatAccent(float[] palette,float angle,float previous) {
        if(palette==null || palette.length==0)palette=FALLBACK;
        float top=hueAt(palette,(270f-angle)/360f);
        float bottom=hueAt(palette,(90f-angle)/360f);
        float best=palette[0],score=-1;
        for(int pass=0;pass<2;pass++){
            for(float hue:palette){
                float candidate=wrap(hue+(pass==0?0f:180f));
                float contrast=Math.min(distance(candidate,top),distance(candidate,bottom));
                float repeat=Float.isFinite(previous)?Math.min(1f,distance(candidate,previous)/60f):1f;
                // Prefer palette colors; use complements only when they offer
                // substantially more visible separation from both edges.
                float rank=contrast*(.55f+.45f*repeat)-(pass==0?0f:15f);
                if(rank>score){best=candidate;score=rank;}
            }
        }
        // If the palette is unusually narrow, use a derived hue that is
        // farther from both pre-beat edge samples rather than a weak flash.
        if(Math.min(distance(best,top),distance(best,bottom))<45f){
            float a=wrap(top+90f), b=wrap(top-90f);
            float aScore=Math.min(distance(a,top),distance(a,bottom));
            float bScore=Math.min(distance(b,top),distance(b,bottom));
            best=aScore>=bScore?a:b;
        }
        return best;
    }

    /** Interpolate in hue, maintaining saturation even across complementary stops. */
    public static float hueAt(float[] palette,float position){
        if(palette==null || palette.length==0)palette=FALLBACK;
        float p=(position%1f+1f)%1f*palette.length;
        int i=Math.min(palette.length-1,(int)p);
        float a=palette[i],b=palette[(i+1)%palette.length];
        float delta=(b-a+540f)%360f-180f;
        return wrap(a+delta*(p-i));
    }
}
