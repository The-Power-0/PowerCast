package org.fireplay;

/** A single coherent palette for the entire perimeter. A real onset changes
 * chroma immediately and holds it until the next onset, never on a timer. */
public final class PartyColorState {
    private static final float[] PALETTE = {200f, 328f, 42f, 267f};
    private int index;
    public PartyColorState(float seed) { reset(seed); }
    public void reset(float seed) {
        float best=Float.MAX_VALUE;
        for(int i=0;i<PALETTE.length;i++){
            float d=Math.abs(PALETTE[i]-seed)%360f;
            d=Math.min(d,360f-d);
            if(d<best){best=d;index=i;}
        }
    }
    public float hue(){return PALETTE[index];}
    public void beat(){index=(index+1)%PALETTE.length;}
}
