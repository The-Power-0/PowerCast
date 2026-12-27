package org.fireplay;

/** Allocation-free, display-clock lighting envelopes. Real accepted PCM accents
 * advance the actual artwork palette; no synthetic beats or hue-wheel spin. */
public final class PartyLighting {
    public float phase, level, top, bottom, left, right;
    private float targetPhase;
    private long last=-1, seen;
    public void reset(){reset(0);}
    public void reset(long accepted){phase=targetPhase=level=top=bottom=left=right=0;last=-1;seen=accepted;}
    public void update(PartySignal s, PartyEngine e, long now, int count) {
        float dt=last<0?1f/60:Math.max(0,Math.min(.10f,(now-last)*.001f));
        last=now;
        count=Math.max(1,count);
        long beats=s.colors.beats();
        if(beats<seen)seen=beats;
        if(beats>seen){
            // Advance to the next artwork swatch, not an arbitrary complement.
            if(count>1)targetPhase+=1f;
            seen=beats;
        }
        phase=smooth(phase,targetPhase,dt,.043f);
        if(Math.abs(phase-targetPhase)<.002f)phase=targetPhase;
        if(phase>=count){phase-=count;targetPhase-=count;}
        // Broad luminance contrast is as important as hue for HDMI sampling.
        float glow=s.activity*(.16f+.20f*s.energy);
        float accent=s.chromaPulse*(.50f+.50f*s.accentStrength);
        float wanted=(glow+(.63f*accent+.15f*s.pulse)*e.chroma)*e.light;
        level=smooth(level,unit(wanted),dt,wanted>level?.023f:.085f);
        float low=mean(s.levels,0,6), mid=mean(s.levels,6,18), high=mean(s.levels,18,24);
        float base=.27f+.22f*e.stage;
        top=smooth(top,unit(base+e.horizontalShape*(.19f*high+.39f*s.snarePulse)+.23f*accent*e.stage),dt,.065f);
        bottom=smooth(bottom,unit(base+e.horizontalShape*(.21f*low+.42f*s.kickPulse)+.23f*accent*e.stage),dt,.065f);
        left=smooth(left,unit(base+e.sideShape*(.19f*low+.17f*mid)+.33f*accent*e.stage),dt,.085f);
        right=smooth(right,unit(base+e.sideShape*(.19f*high+.17f*mid)+.33f*accent*e.stage),dt,.085f);
    }
    public int swatch(int side,int count){return ((int)phase+side)%Math.max(1,count);}
    public float blend(){float p=phase-(int)phase;return p*p*(3f-2f*p);}
    private static float mean(float[] x,int from,int to){
        float sum=0;for(int i=from;i<to;i++)sum+=unit(x[i]);return sum/(to-from);
    }
    private static float smooth(float a,float b,float dt,float tau){return a+(b-a)*(1f-(float)Math.exp(-dt/tau));}
    private static float unit(float x){return Float.isFinite(x)?Math.max(0,Math.min(1,x)):0;}
}
