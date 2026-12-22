package org.fireplay;

/**
 * AirPlay progress uses unsigned 32-bit RTP ticks at 44.1 kHz in our
 * receiver. An audio-timestamp anchor advances only when packets arrive.
 */
public final class PlaybackProgress {
    private static final long MASK = 0xffffffffL;
    private static final long RATE = 44100L;
    private static final long MAX_DURATION = 12 * 60 * 60 * RATE;
    public final long elapsedTicks, durationTicks, anchor;

    private PlaybackProgress(long elapsed, long duration, long anchor) {
        this.elapsedTicks = elapsed;
        this.durationTicks = duration;
        this.anchor = anchor;
    }
    public static PlaybackProgress from(long start, long current, long end, long anchor) {
        if (start < 0 || current < 0 || end < 0 ||
                start > MASK || current > MASK || end > MASK) return null;
        long duration = delta(start, end), elapsed = delta(start, current);
        if (duration < RATE || duration > MAX_DURATION || elapsed > duration) return null;
        return new PlaybackProgress(elapsed, duration, anchor >= 0 ? anchor : -1);
    }
    public long elapsedMillis(long latestRtp) {
        long ticks = elapsedTicks;
        if (anchor >= 0 && latestRtp >= 0 && (anchor >>> 32) == (latestRtp >>> 32)) {
            long movement = delta(anchor, latestRtp);
            // A discontinuous/backwards clock or flush should not fake song
            // completion. Allow the final buffered seconds to reach 100%.
            if (movement <= durationTicks - ticks + 2 * RATE)
                ticks = Math.min(durationTicks, ticks + movement);
        }
        return ticks * 1000 / RATE;
    }
    public long durationMillis() { return durationTicks * 1000 / RATE; }
    private static long delta(long start, long end) { return (end - start) & MASK; }
}
