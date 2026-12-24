package org.fireplay;

import java.util.Arrays;

/** Real PCM spectrum drives mirrored side meters and chromatic beat bands.
 * Relative bass/RMS transients allow quieter recordings to trigger changes. */
public final class PartySignal {
    public static final int SIDE_BANDS = 12;
    public final float[] levels = new float[SIDE_BANDS];
    public final PartyColorState colors = new PartyColorState(347f);
    public float pulse;
    public boolean audible;
    private float bassAverage, rmsAverage, prevBass, prevRms;
    private long last = -1, lastBeat = -1000, sequence;
    public void reset(float hue) {
        Arrays.fill(levels,0f);
        colors.reset(hue);
        pulse = bassAverage = rmsAverage = prevBass = prevRms = 0;
        audible = false; last=-1; lastBeat=-1000; sequence=0;
    }
    public void update(float[] sample, boolean receiving, long now, float reactivity) {
        float dt = last < 0 ? .0167f : Math.max(.001f, Math.min(.25f,(now-last)*.001f));
        last = now;
        float rms = receiving ? unit(sample[24]) : 0;
        float bass = receiving ? unit(sample[25]) : 0;
        float gain = Math.max(.25f,Math.min(1.5f,reactivity));
        // Signal floor ~-80 dBFS. Not the old absolute .015 smoothed energy gate.
        audible = receiving && rms > .00015f;
        boolean beat = audible && now-lastBeat >= 230 &&
            ((bass > Math.max(.00025f,bassAverage*1.30f) &&
               bass > prevBass + Math.max(.00015f,prevBass*.15f)) ||
             (rms > Math.max(.00025f,rmsAverage*1.42f) &&
               rms > prevRms + Math.max(.00015f,prevRms*.20f)));
        if (beat) { lastBeat=now; sequence++; pulse=1; }
        else pulse *= (float)Math.exp(-dt/.19f);
        if (pulse < .002f) pulse=0;
        bassAverage += (bass-bassAverage)*coef(dt,.65f);
        rmsAverage += (rms-rmsAverage)*coef(dt,.65f);
        prevBass=bass; prevRms=rms;
        for(int i=0;i<SIDE_BANDS;i++){
            float peak = audible ? Math.max(unit(sample[i*2]),unit(sample[i*2+1])) : 0;
            // Native spectrum is logarithmic. Modest expansion to avoid all bars
            // looking full, then independent attack/release per band.
            float next=unit(peak*peak*gain);
            levels[i]+=(next-levels[i])*coef(dt,next>levels[i]?.035f:.20f);
            if(levels[i]<.002f)levels[i]=0;
        }
        // Relative color movement remains visible even on steady, quiet music.
        colors.update(now,audible,sequence,unit((float)Math.sqrt(rms)*gain),gain);
    }
    private static float coef(float dt,float tau){return 1f-(float)Math.exp(-dt/tau);}
    private static float unit(float x){return Float.isFinite(x)?Math.max(0f,Math.min(1f,x)):0f;}
}
