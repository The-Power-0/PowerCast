package org.fireplay;

/** Hue timing for HDMI ambient-light sampling. No opacity pulses: every
 * accepted beat advances to a distinct chromatic hue at stable brightness.
 * A minimum dwell prevents rapid color oscillation; steady music still moves. */
public final class PartyColorState {
    public static final long MIN_STEP_MS = 360;
    public static final long TRANSITION_MS = 150;
    private float from, to, hue;
    private long lastStep = -1, seenBeat = -1;
    private boolean wasPlaying;

    public PartyColorState(float seed) { reset(seed); }
    public void reset(float seed) {
        from = to = hue = wrap(seed);
        lastStep = -1;
        seenBeat = -1;
        wasPlaying = false;
    }
    public float hue() { return hue; }
    public float update(long now, boolean playing, long beat, float energy, float reactivity) {
        if (!playing) {
            // Finish the last transition rather than freezing between colors.
            sample(now);
            wasPlaying = false;
            seenBeat = beat;
            return hue;
        }
        if (!wasPlaying) {
            wasPlaying = true;
            lastStep = now;
            seenBeat = beat;
            from = to = hue;
            return hue;
        }
        sample(now);
        boolean onset = beat != seenBeat;
        seenBeat = beat;
        float gain = Math.max(.25f, Math.min(1.5f, reactivity));
        float loudness = Math.max(0f, Math.min(1f, energy));
        long fallback = (long)(1450 - 480*loudness - 250*gain);
        long age = now-lastStep;
        if ((onset && age >= MIN_STEP_MS) || age >= Math.max(650, fallback)) {
            from = hue;
            // Use large, distinct hue steps, independent of the artwork's
            // chroma or brightness. Interpolate in hue, not RGB through gray.
            to = from + 65f + 35f*gain;
            lastStep = now;
        }
        return hue;
    }
    private void sample(long now) {
        if (lastStep < 0) return;
        float t = Math.max(0f, Math.min(1f, (now-lastStep)/(float)TRANSITION_MS));
        t = t*t*(3-2*t);
        hue = wrap(from + (to-from)*t);
    }
    private static float wrap(float degrees) {
        return (degrees % 360f + 360f) % 360f;
    }
}
