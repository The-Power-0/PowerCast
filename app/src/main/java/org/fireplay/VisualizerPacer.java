package org.fireplay;

/** Vsync-clocked renderer throttling. No catch-up frames, no allocations.
 * Auto reacts to sustained missed display callbacks, not a GPU benchmark. */
public final class VisualizerPacer {
    public static final int AUTO = 0;
    private static final int[] LEVELS = {15, 24, 30, 45, 60};
    private final int maxRate, requested;
    private final long displayPeriod;
    private int rate, playbackCap=60, samples, late, healthyWindows;
    private long next, lastVsync, windowStart;
    public VisualizerPacer(int requested, float displayHz) { this(requested, displayHz, 60); }
    public VisualizerPacer(int requested, float displayHz, int ceiling) {
        float hz = Float.isFinite(displayHz) && displayHz >= 15 && displayHz <= 240 ? displayHz : 60;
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
        // Even a 60 Hz animation only needs 30 spectral measurements per
        // second. Vinyl needs activity detection, not a spectrum.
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
                    if (samples >= 15 && late * 5 >= samples) {
                        int lower = Math.min(rate, 15);
                        for (int level : LEVELS) if (level < rate) lower = Math.max(lower, level);
                        change(lower); healthyWindows = 0;
                    } else if (samples >= 15 && late * 20 <= samples) {
                        if (playbackCap < maxRate) healthyWindows=0;
                        else if (++healthyWindows >= 5) {
                            int higher = maxRate;
                            for (int level : LEVELS) if (level > rate) { higher = Math.min(maxRate, level); break; }
                            change(higher); healthyWindows = 0;
                        }
                    } else healthyWindows = 0;
                    samples = late = 0; windowStart = nanos;
                }
            }
        } else windowStart = nanos;
        lastVsync = nanos;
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

