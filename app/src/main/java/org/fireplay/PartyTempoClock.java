package org.fireplay;

/** A continuously integrated sweep, one revolution per eight observed beats.
 * Native confidence is preferred; a conservative real-accent interval estimate
 * supports the Legacy analyzer. No generated beats, no frame-count timing. */
public final class PartyTempoClock {
    private long last=-1, lastAccent=-1;
    private float period, evidence, speed;
    public float angle, displayedBpm;
    public void reset(){
        last=lastAccent=-1; period=evidence=speed=angle=displayedBpm=0;
    }
    public void update(long now,boolean audible,int bpm,int confidence,long accent,float motion) {
        float dt=last<0?0:Math.max(0,Math.min(.10f,(now-last)*.001f));last=now;
        long at=PartyBeatTimeline.time(accent);
        if(at>lastAccent && at<=now && now-at<=200){
            if(lastAccent>=0){
                float interval=at-lastAccent;
                if(interval>=95&&interval<=1800){
                    while(interval<333.33f)interval*=2;
                    while(interval>857.14f)interval*=.5f;
                    if(period<=0){period=interval;evidence=.1f;}
                    else if(Math.abs(interval-period)/period<.14f){
                        period+=(interval-period)*.20f;evidence=Math.min(1,evidence+.16f);
                    }else{evidence=Math.max(0,evidence-.17f);if(evidence<.15f)period=interval;}
                }else if(interval>1800){period=evidence=0;}
            }
            lastAccent=at;
        }
        if(!audible){speed=displayedBpm=0;return;}
        boolean recent=lastAccent>=0&&now-lastAccent<2200;
        float target=recent&&bpm>=70&&bpm<=180&&confidence>=400?bpm:
            recent&&evidence>=.54f&&period>0?60000f/period:0;
        displayedBpm+=(target-displayedBpm)*(1f-(float)Math.exp(-dt/.45f));
        if(target==0&&displayedBpm<.25f)displayedBpm=0;
        // Hosting looks affect speed only as a multiplier, not beat detection.
        float wanted=displayedBpm*.75f*Math.max(0,Math.min(1,motion));
        speed+=(wanted-speed)*(1f-(float)Math.exp(-dt/.15f));
        angle=(angle+speed*dt)%360f;
    }
}
