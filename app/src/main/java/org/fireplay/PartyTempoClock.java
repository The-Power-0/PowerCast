package org.fireplay;

/** A continuously integrated sweep, one revolution per eight observed beats.
 * Native confidence is preferred; a conservative real-accent interval estimate
 * supports the Legacy analyzer. No generated beats, no frame-count timing. */
public final class PartyTempoClock {
    private long last=-1, lastAccent=-1, trustedAt=-1, ignoreThrough=-1, quietSince=-1;
    private float trustedBpm;
    public boolean holding;
    private float period, evidence, speed;
    public float angle, displayedBpm;
    public void reset(){
        last=lastAccent=trustedAt=ignoreThrough=quietSince=-1;
        period=evidence=speed=angle=displayedBpm=trustedBpm=0;holding=false;
    }
    /** Avoid borrowing an already-presented previous-track accent. */
    public void trackChanged(long now){
        reset();ignoreThrough=now;
    }
    public void update(long now,boolean audible,int bpm,int confidence,long accent,float motion) {
        float dt=last<0?0:Math.max(0,Math.min(.10f,(now-last)*.001f));last=now;
        long at=PartyBeatTimeline.time(accent);
        if(!audible){
            // Freeze immediately on silence. A single missing PCM frame
            // must not erase a good tempo; sustained silence does.
            if(quietSince<0)quietSince=now;
            if(now-quietSince>=500){
                lastAccent=trustedAt=-1;period=evidence=speed=displayedBpm=trustedBpm=0;
                ignoreThrough=now;holding=false;
            }
            return;
        }
        quietSince=-1;
        boolean newAccent=at>ignoreThrough && at>lastAccent && at<=now && now-at<=200;
        if(newAccent){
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
        // Renew on real observed evidence, never on a stale confidence
        // value returned on every draw. Keep sweep motion across short gaps,
        // but never generate an onset, kick or hat from the cached tempo.
        boolean nativeTrust=bpm>=70&&bpm<=180&&confidence>=400;
        float candidate=nativeTrust?bpm:evidence>=.54f&&period>0?60000f/period:0;
        if(newAccent&&candidate>0){
            trustedBpm=candidate;trustedAt=at;
        }
        boolean valid=trustedAt>=0&&now-trustedAt<8000;
        holding=valid&&(!nativeTrust||now-trustedAt>=2200);
        float target=valid?trustedBpm:0;
        displayedBpm+=(target-displayedBpm)*(1f-(float)Math.exp(-dt/.45f));
        if(target==0&&displayedBpm<.25f)displayedBpm=0;
        // Hosting looks affect speed only as a multiplier, not beat detection.
        float wanted=displayedBpm*.75f*Math.max(0,Math.min(1,motion));
        speed+=(wanted-speed)*(1f-(float)Math.exp(-dt/.15f));
        angle=(angle+speed*dt)%360f;
    }
}
