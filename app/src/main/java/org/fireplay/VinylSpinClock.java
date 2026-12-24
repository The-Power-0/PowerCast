package org.fireplay;

/** Monotonic presentation-clock motor, independent of analysis and frame count.
 * Analytic integration preserves angular displacement across missed frames. */
public final class VinylSpinClock {
    public static final double DEGREES_PER_SECOND = 200.0; // 33 1/3 rpm
    private long last = -1;
    private double angle, speed;
    public float step(long frameNanos, boolean playing) {
        if (last < 0) { last = frameNanos; return (float)angle; }
        if (frameNanos <= last) return (float)angle;
        double dt = (frameNanos-last)*1e-9;
        last = frameNanos;
        // A long lifecycle gap must not animate stale content on resume.
        if (dt > 2.0) { speed = 0; return (float)angle; }
        double target = playing ? DEGREES_PER_SECOND : 0;
        double tau = playing ? .20 : .16;
        double decay = Math.exp(-dt/tau);
        angle = (angle + target*dt + (speed-target)*tau*(1-decay)) % 360;
        speed = target+(speed-target)*decay;
        if (!playing && speed < .1) speed = 0;
        return (float)angle;
    }
    public void reset() { last=-1; angle=speed=0; }
}
