package org.fireplay;

/** Independent kick/bass, hat/high-frequency and 24 band presentation envelopes.
 * Only true timestamped events and delayed PCM can raise the rails. */
public final class PartyLighting {
    public float top,bottom,hatLight,bassLight,meterLight,haloLight;
    public final float[] meters=new float[24], meterCues=new float[24];
    private final float[] rawMeters=new float[24];
    private float peakEnvelope=.90f;
    public float meterScale=1f;
    public int clippedBands;
    public final PartyTempoClock tempo=new PartyTempoClock();
    private long last=-1;
    public void reset(){
        top=bottom=hatLight=bassLight=meterLight=haloLight=0;last=-1;
        resetMeters();tempo.reset();
    }
    public void resetMeters(){
        java.util.Arrays.fill(meters,0);java.util.Arrays.fill(meterCues,0);
        peakEnvelope=.90f;meterScale=1f;clippedBands=0;
    }
    public void update(float[] pcm,boolean receiving,PartySignal s,PartyEngine e,long now,
                       long kick,long hat,long accent,int hold,int bpm,int confidence) {
        float dt=last<0?1f/60:Math.max(0,Math.min(.10f,(now-last)*.001f));
        last=now;
        float low=receiving?Math.max(peak(s.levels,0,5),.72f*peak(pcm,0,5)):0;
        float high=receiving?Math.max(peak(s.levels,19,24), (float)Math.sqrt(peak(pcm,18,24))):0;
        float rawBass=receiving?unit(pcm[25]):0;
        // The bass rail listens to the low spectrum and real kick events.
        // Legacy accents have no drum typing; never let one fake a hi-hat.
        int kind=PartyBeatTimeline.kind(accent);
        if((kind&(PartyBeatTimeline.KICK|PartyBeatTimeline.SNARE|PartyBeatTimeline.HAT))==0&&low>.08f&&rawBass>.003f
                &&PartyBeatTimeline.time(accent)>PartyBeatTimeline.time(kick))kick=accent;
        float k=event(kick,now,Math.max(60,Math.min(180,hold)),95,1f);
        float h=event(hat,now,Math.max(45,Math.min(90,hold/2)),55,2.5f);
        // Geometry is a fast envelope, independent of the longer HDMI
        // brightness hold. Rapid rolls can move the edges even as the
        // light remains visible to the external sampling box.
        float quickKick=event(kick,now,18,42,1f);
        float quickHat=event(hat,now,12,30,2.5f);
        float bass=unit(.38f*low+.29f*(float)Math.sqrt(rawBass)+.84f*k);
        float hats=unit(.62f*high+.95f*h);
        float light=e.light;
        float rail= .04f+.08f*e.stage;
        float bWanted=unit((.045f*s.activity+.94f*bass)*light);
        float hWanted=unit((.035f*s.activity+.94f*hats)*light);
        bassLight=smooth(bassLight,bWanted,dt,bWanted>bassLight?.008f:.070f);
        hatLight=smooth(hatLight,hWanted,dt,hWanted>hatLight?.006f:.040f);
        float bassMotion=unit(.32f*low+.27f*(float)Math.sqrt(rawBass)+.94f*quickKick);
        float hatMotion=unit(.54f*high+.96f*quickHat);
        float bottomWanted=unit(rail+.88f*bassMotion*(.82f+.18f*e.horizontalShape));
        float topWanted=unit(rail+.88f*hatMotion*(.82f+.18f*e.horizontalShape));
        bottom=smooth(bottom,bottomWanted,dt,bottomWanted>bottom?.009f:.038f);
        top=smooth(top,topWanted,dt,topWanted>top?.007f:.030f);
        meterLight=smooth(meterLight,light*s.activity,dt,.035f);
        haloLight=smooth(haloLight,light*s.activity*(.24f+.3f*s.energy+.28f*e.stage*s.chromaPulse),dt,.09f);
        // All 24 independent PCM bands drive local bars, no fake bouncing.
        // A softer curve exposes quieter music while preserving zero/silence.
        float a=1f-(float)Math.exp(-dt/.010f),r=1f-(float)Math.exp(-dt/.050f);
        // Normalize only the displayed geometry. Slow peak adaptation leaves
        // individual attacks intact; a monotone soft knee keeps headroom even
        // during the first loud transient. Never modify PCM or light cues.
        float peak=0;
        clippedBands=0;
        for(int i=0;i<24;i++){
            float raw=receiving?(float)Math.sqrt(Math.max(0,unit(pcm[i])-.025f))*1.10f*e.gain:0;
            rawMeters[i]=raw;
            peak=Math.max(peak,raw);
            if(raw>=1f)clippedBands++;
        }
        peakEnvelope=smooth(peakEnvelope,Math.max(.90f,peak),dt,peak>peakEnvelope?.35f:2.5f);
        meterScale=.90f/Math.max(.90f,peakEnvelope);
        for(int i=0;i<24;i++){
            float input=rawMeters[i]*meterScale;
            float extra=Math.max(0,input-.72f);
            float target=input<=.72f?input:.72f+.28f*extra/(.28f+extra);
            meters[i]+=(target-meters[i])*(target>meters[i]?a:r);
            if(meters[i]<.001f)meters[i]=0;
            float cue=unit(rawMeters[i]);
            meterCues[i]+=(cue-meterCues[i])*(cue>meterCues[i]?a:r);
            if(meterCues[i]<.001f)meterCues[i]=0;
        }
        tempo.update(now,receiving&&s.audible,bpm,confidence,accent,e.motion);
    }
    /** Stable mapping: left even, right odd; every frequency gets an independent
     * vertical slot, both sides cover the complete low-to-high range. */
    public static int sideBand(int slot,boolean right){return Math.max(0,Math.min(11,slot))*2+(right?1:0);}
    private static float event(long e,long now,int hold,int decay,float scale){
        long at=PartyBeatTimeline.time(e),age=now-at;
        if(at<0||age<0||age>hold+decay*3)return 0;
        float strength=unit(PartyBeatTimeline.strength(e)*scale);
        return strength*(age<=hold?1f:(float)Math.exp(-(age-hold)/(float)decay))*unit((hold+decay*3-age)/(float)decay);
    }
    private static float peak(float[] x,int from,int to){
        float p=0;for(int i=from;i<to;i++)p=Math.max(p,unit(x[i]));return p;
    }
    private static float smooth(float a,float b,float dt,float tau){return a+(b-a)*(1f-(float)Math.exp(-dt/tau));}
    private static float unit(float x){return Float.isFinite(x)?Math.max(0,Math.min(1,x)):0;}
}
