package org.fireplay;

/** Continuous palette rotation powered by PCM energy, with a short phase
 * impulse from each timestamped attack. No idle animation or synthetic beats. */
public final class PartyColorState {
    private float angle, remaining;
    private long beats;
    public PartyColorState() { reset(); }
    public void reset(){angle=remaining=0;beats=0;}
    public float angle(){return angle;}
    public long beats(){return beats;}
    public void beat(){beat(1f);}
    public void beat(float motion){
        motion=Math.max(0f,Math.min(1f,motion));
        // Immediate chromatic movement on onset, followed by a fast,
        // smooth continuation rather than a long delayed color transition.
        angle=PartyPalette.wrap(angle+35f*motion);
        remaining=Math.min(100f,remaining+45f*motion);
        beats++;
    }
    public void advance(float dt,float energy,boolean playing){advance(dt,energy,playing,1f);}
    public void advance(float dt,float energy,boolean playing,float motion){
        if(!playing){remaining=0;return;}
        dt=Math.max(0,Math.min(.25f,dt));
        float shift=remaining*(1f-(float)Math.exp(-dt/.065f));
        remaining-=shift;
        angle=PartyPalette.wrap(angle+shift+dt*85f*Math.max(0f,Math.min(1f,motion))*Math.max(0f,Math.min(1f,energy)));
    }
}
