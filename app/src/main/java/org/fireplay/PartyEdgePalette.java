package org.fireplay;

/** Cached 1024-entry four-swatch sweep, sampled at fixed screen coordinates.
 * Opaque RGB modulation avoids per-pixel gradient evaluation and blending at
 * TV resolution. Rebuild on artwork/settings changes, never on a frame. */
public final class PartyEdgePalette {
    private static final int MASK=1023;
    private final int[] table=new int[MASK+1];
    public void rebuild(int[] colors){
        for(int i=0;i<table.length;i++){
            int segment=i>>8, frac=i&255;
            int a=colors[segment], b=colors[(segment+1)&3];
            table[i]=0xff000000|mix(a,b,16,frac)<<16|mix(a,b,8,frac)<<8|mix(a,b,0,frac);
        }
    }
    private static int mix(int a,int b,int shift,int f){
        int x=(a>>shift)&255,y=(b>>shift)&255;
        return (x*(256-f)+y*f+128)>>8;
    }
    public static int angle(float x,float y,float cx,float cy){
        return ((int)Math.round(Math.atan2(y-cy,x-cx)*1024/(2*Math.PI)))&MASK;
    }
    public static int rotation(float degrees){return Math.round(degrees*1024/360f)&MASK;}
    public int color(int angle,int rotation,float gain){
        int c=table[(angle-rotation)&MASK];
        int scale=Math.round(Math.max(0,Math.min(1,gain))*256);
        return 0xff000000|(((c>>16)&255)*scale>>8)<<16|(((c>>8)&255)*scale>>8)<<8|((c&255)*scale>>8);
    }
    /** Always a modest real-audio-dependent field, never a generated flash.
     * The cue stays independent and brightness zero is truly off. */
    public static float railGain(float activity,float light,float cue){
        return Math.max(0,Math.min(1,.17f*activity*light+.96f*cue));
    }
    public static float sideGain(float meterLight,float level){
        return Math.max(0,Math.min(1,meterLight*(.13f+.87f*level)));
    }
}
