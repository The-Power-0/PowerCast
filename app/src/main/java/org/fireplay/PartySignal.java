package org.fireplay;

import java.util.Arrays;

/** Real PCM attacks drive the horizontal strips; independent 8-band meters
 * use spectral energy. UI frames cannot invent beats or repeat old ones. */
public final class PartySignal {
    public static final int SIDE_BANDS = 8;
    public final float[] levels = new float[SIDE_BANDS];
    public final PartyColorState colors = new PartyColorState(347f);
    public float pulse;
    public boolean audible;
    private long last=-1, seenBeat=-1;
    public void reset(float hue) {
        Arrays.fill(levels,0f); colors.reset(hue);
        pulse=0; audible=false; last=-1; seenBeat=-1;
    }
    public void update(float[] sample, boolean receiving, long now, float reactivity, long beatAt) {
        float dt=last<0?.0167f:Math.max(.001f,Math.min(.25f,(now-last)*.001f));
        last=now;
        float gain=Math.max(.25f,Math.min(1.5f,reactivity));
        if(beatAt<0)seenBeat=-1;
        if(beatAt>seenBeat && beatAt<=now){
            // Do not replay stale events after a suspended or overloaded UI.
            if(now-beatAt<=180)colors.beat();
            seenBeat=beatAt;
        }
        long age=beatAt>0?now-beatAt:Long.MAX_VALUE;
        boolean activeBeat=age>=0 && age<=180;
        audible=(receiving && unit(sample[24])>.00015f)||activeBeat;
        pulse=activeBeat?unit(gain*(float)Math.exp(-age/80.0)):0;
        float attack=coef(dt,.025f), release=coef(dt,.115f);
        for(int i=0;i<SIDE_BANDS;i++){
            int j=i*3;
            float peak=audible?Math.max(unit(sample[j]),Math.max(unit(sample[j+1]),unit(sample[j+2]))):0;
            // Expand the useful dB range of the log spectrum rather than
            // holding every band at nearly full width throughout loud tracks.
            float target=unit((peak-.13f)*1.28f*gain);
            target*=target;
            levels[i]+=(target-levels[i])*(target>levels[i]?attack:release);
            if(levels[i]<.002f)levels[i]=0;
        }
    }
    private static float coef(float dt,float tau){return 1f-(float)Math.exp(-dt/tau);}
    private static float unit(float x){return Float.isFinite(x)?Math.max(0f,Math.min(1f,x)):0f;}
}
