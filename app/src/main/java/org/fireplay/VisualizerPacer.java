package org.fireplay;

/** Vsync-clocked renderer throttling. No catch-up frames, no allocations.
 * Auto reacts to sustained missed display callbacks, not a GPU benchmark. */
public final class VisualizerPacer {
    public static final int AUTO = 0;
    private static final int[] LEVELS = {15, 24, 30, 45, 60};
    private final int maxRate, requested;
    private final long displayPeriod;
    private final int displayRate;
    private final boolean preferSmooth;
    private int rate, playbackCap=60, samples, late, healthyWindows;
    private long next, lastVsync, windowStart;
    private boolean lowDetail;
    public boolean reducedDetail(){return preferSmooth&&(lowDetail||playbackCap<maxRate);}
    public String limitReason(){
        if(playbackCap<rate)return "audio protection";
        if(requested!=AUTO&&rate<maxRate)return "selected FPS";
        if(rate<maxRate)return "display callback pressure";
        if(reducedDetail())return "reduced detail";
        return maxRate<60?"display / mode ceiling":"full refresh";
    }
    public VisualizerPacer(int requested, float displayHz) { this(requested, displayHz, 60); }
    public VisualizerPacer(int requested, float displayHz, int ceiling) { this(requested,displayHz,ceiling,false); }
    public VisualizerPacer(int requested, float displayHz, int ceiling,boolean preferSmooth) {
        this.preferSmooth=preferSmooth;
        float hz = Float.isFinite(displayHz) && displayHz >= 15 && displayHz <= 240 ? displayHz : 60;
        displayRate=Math.round(hz);
        maxRate = Math.max(15, Math.min(Math.max(15, Math.min(60, ceiling)), Math.round(hz)));
        displayPeriod = (long)(1_000_000_000.0 / hz);
        this.requested = requested == AUTO ? AUTO : Math.max(15, Math.min(60, requested));
        rate = this.requested == AUTO ? maxRate : Math.min(maxRate, this.requested);
    }
    public int rate() { return Math.min(rate, playbackCap); }
    /** Audio protection overrides even a manually selected frame rate. */
    public void setPlaybackCap(int cap) {
        int old=rate();
        playbackCap=Math.max(15,Math.min(60,cap));
        if(rate()!=old){next=0;samples=late=healthyWindows=0;windowStart=lastVsync;}
    }
    public static int analysisRate(int requested, int analysis) {
        // This applies to legacy/non-Party polling only. Adaptive Party
        // captures every native hop and interpolates on display vsync.
        int target = requested == AUTO ? 30 : Math.max(15, Math.min(30, requested));
        return analysis == 2 ? Math.min(20, target) : target;
    }
    /** Hold a short run of output writes across worker/AAudio scheduling gaps. */
    public static long activityHoldMs(int analysis) { return analysis == 2 ? 650L : 450L; }
    public boolean frame(long nanos) {
        if (lastVsync != 0) {
            long gap = nanos - lastVsync;
            if (gap <= 0) return false;
            if (gap > 500_000_000L) {
                next = 0; samples = late = healthyWindows = 0; windowStart = nanos;
            } else if (requested == AUTO && playbackCap >= rate) {
                samples++;
                if (gap > displayPeriod * 3 / 2) late++;
                if (nanos - windowStart >= 2_000_000_000L) {
                    // Drop only after a sustained load, recover slowly.
                    if (samples >= 15 && late * (preferSmooth?3:5) >= samples) {
                        // First try cheaper drawing at the existing refresh;
                        // only sustained pressure in that mode reduces FPS.
                        if(preferSmooth&&!lowDetail)lowDetail=true;
                        else {
                            int lower = Math.min(rate, 15);
                            if(preferSmooth && displayRate==60)lower=rate>30?30:15;
                            else for (int level : LEVELS) if (level < rate) lower = Math.max(lower, level);
                            change(lower);
                        }
                        healthyWindows = 0;
                    } else if (samples >= 15 && late * 20 <= samples) {
                        if (playbackCap < maxRate) healthyWindows=0;
                        else if (++healthyWindows >= (preferSmooth?(rate<maxRate?2:3):5)) {
                            if(preferSmooth&&rate>=maxRate)lowDetail=false;
                            else {
                                int higher = maxRate;
                                if(preferSmooth && displayRate==60)higher=Math.min(maxRate,rate<30?30:60);
                                else for (int level : LEVELS) if (level > rate) { higher = Math.min(maxRate, level); break; }
                                change(higher);
                            }
                            healthyWindows = 0;
                        }
                    } else healthyWindows = 0;
                    samples = late = 0; windowStart = nanos;
                }
            }
        } else windowStart = nanos;
        lastVsync = nanos;
        // At the physical refresh rate, every real vsync is one frame.
        // A second deadline grid can incorrectly skip an early/jittery
        // callback even when there is capacity for a full-rate draw.
        if(rate()>=displayRate){next=0;return true;}
        final long period = 1_000_000_000L / rate();
        // For fractional display cadence (24 or 45 on a 60 Hz TV), maintain
        // a deadline grid rather than round every frame to a vsync multiple.
        final long tolerance = 1_000_000L;
        if (next == 0) { next = nanos + period; return true; }
        if (nanos + tolerance < next) return false;
        next += ((nanos + tolerance - next) / period + 1) * period;
        return true;
    }
    private void change(int newRate) {
        if (newRate != rate) { rate = newRate; next = 0; }
    }
    public void sleep() {
        next = lastVsync = windowStart = 0;
        samples = late = healthyWindows = 0;
    }
}

