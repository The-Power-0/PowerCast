package org.fireplay;

import java.util.Arrays;

/** Real PCM attacks drive the horizontal contours. All 24 independent FFT
 * bands form smooth side profiles; UI frames cannot manufacture beat events. */
public final class PartySignal {
    public static final int SIDE_BANDS = 24;
    public final float[] levels = new float[SIDE_BANDS];
    public final PartyColorState colors = new PartyColorState();
    public float pulse, chromaPulse, activity, energy;
    public boolean audible;
    private long last=-1, seenBeat=-1, acceptedBeat=-1;
    public void reset() {
        Arrays.fill(levels,0f); colors.reset();
        pulse=chromaPulse=activity=energy=0; audible=false; last=-1; seenBeat=-1; acceptedBeat=-1;
    }
    public void update(float[] sample, boolean receiving, long now, float reactivity, long beatAt) {
        float dt=last<0?.0167f:Math.max(.001f,Math.min(.25f,(now-last)*.001f));
        last=now;
        float gain=Math.max(.25f,Math.min(1.5f,reactivity));
        if(beatAt<0){seenBeat=-1;acceptedBeat=-1;}
        boolean onset=beatAt>seenBeat && beatAt<=now;
        if(onset){
            if(now-beatAt<=180){colors.beat();acceptedBeat=beatAt;}
            seenBeat=beatAt;
        }
        long age=beatAt>0?now-beatAt:Long.MAX_VALUE;
        boolean activeBeat=beatAt==acceptedBeat && age>=0 && age<=230;
        float rms=receiving?unit(sample[24]):0f;
        audible=rms>.00015f||activeBeat;
        // Start at full attack; ease out to exactly zero without a tail jump.
        float p=activeBeat?unit(gain*(float)Math.exp(-age/90.0)):0;
        pulse=p*(activeBeat?unit((230-age)/55f):0f);
        // A saturated beat cue holds for 90 ms (5+ frames at 60 Hz) before
        // easing out; HDMI boxes can react to an actual hue change.
        float chroma=activeBeat?unit((190-age)/100f):0;
        chromaPulse=chroma*chroma*(3f-2f*chroma);
        activity+=( (audible?1f:0f)-activity)*coef(dt,audible?.045f:.21f);
        energy+=(unit((float)Math.sqrt(rms)*gain)-energy)*coef(dt,.12f);
        if(activity<.002f)activity=0;
        if(!audible&&energy<.002f)energy=0;
        colors.advance(dt,energy,audible);
        float attack=coef(dt,.025f), release=coef(dt,.125f);
        for(int i=0;i<SIDE_BANDS;i++){
            float peak=receiving?unit(sample[i]):0;
            float target=unit((peak-.13f)*1.28f*gain);
            target*=target;
            levels[i]+=(target-levels[i])*(target>levels[i]?attack:release);
            if(levels[i]<.002f)levels[i]=0;
        }
    }
    private static float coef(float dt,float tau){return 1f-(float)Math.exp(-dt/tau);}
    private static float unit(float x){return Float.isFinite(x)?Math.max(0f,Math.min(1f,x)):0f;}
}
