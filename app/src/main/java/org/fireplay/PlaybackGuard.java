package org.fireplay;

/** Worker-owned protection for reactive visuals. A real audio fault is more
 * important than a requested display rate. Counters are cumulative within an
 * audio connection; idle/restart samples only establish a fresh baseline. */
public final class PlaybackGuard {
    private int cap, healthy=0;
    private final int ceiling, cleanSeconds;
    public PlaybackGuard(){this(60);}
    public PlaybackGuard(int max){this(max,max);}
    // Start at the selected ceiling unless a caller supplies a lower initial cap.
    public PlaybackGuard(int max,int initial){this(max,initial,15);}
    /** Party can recover promptly after an isolated fault, while sustained
     * counter increases still step down immediately and reset the timer. */
    public PlaybackGuard(int max,int initial,int recoverySamples){
        ceiling=Math.max(15,Math.min(60,max));cap=Math.max(15,Math.min(ceiling,initial));
        cleanSeconds=Math.max(3,recoverySamples);
    }
    private long xruns=-1, drops=-1, errors=-1;
    public int cap(){return cap;}
    public void rebase(){xruns=drops=errors=-1;healthy=0;}
    public int observe(boolean running,long x,long d,long e){
        if(!running||xruns<0||x<xruns||d<drops||e<errors){
            if(!running){rebase();return cap;}
            xruns=x;drops=d;errors=e;healthy=0;return cap;
        }
        boolean pressure=x>xruns||d>drops||e>errors;
        xruns=x;drops=d;errors=e;
        if(pressure){
            healthy=0;
            cap=cap>30?30:cap>24?24:15;
        }else if(cap<ceiling && ++healthy>=cleanSeconds){
            cap=Math.min(ceiling,cap<24?24:cap<30?30:60);
            healthy=0;
        }
        return cap;
    }
}

