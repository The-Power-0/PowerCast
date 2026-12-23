package org.fireplay;

import java.util.Arrays;

/** Frame-rate independent smoothing and bass-onset detection; audio is never modified. */
public final class VisualizerDynamics {
    public static final int BANDS = 24;
    public static final int VALUES = 26;
    public final float[] bands = new float[BANDS];
    public final float[] peaks = new float[BANDS];
    private final long[] peakUntil = new long[BANDS];
    public float energy, pulse, rotation, phase;
    public long beatSequence;
    private float baseline, previousBass, spinSpeed;
    private long lastTime = -1, lastBeat = -1000, beatUntil = -1;

    public void reset() {
        Arrays.fill(bands, 0f);
        Arrays.fill(peaks, 0f);
        Arrays.fill(peakUntil, 0L);
        energy = pulse = rotation = phase = baseline = previousBass = spinSpeed = 0;
        lastTime = -1; lastBeat = -1000; beatUntil = -1; beatSequence = 0;
    }
    public void update(float[] sample, boolean receiving, long now, float intensity) {
        float dt = lastTime < 0 ? 1f/30 : Math.max(0.001f, Math.min(.15f, (now-lastTime)/1000f));
        lastTime = now;
        float gain = Math.max(0f, Math.min(2f, intensity));
        // Shared coefficients rather than 24 individual exponential calls.
        float attack = coefficient(dt, .045f), release = coefficient(dt, .19f);
        for (int i=0; i<BANDS; i++) {
            float target = receiving ? unit(sample[i] * gain) : 0f;
            bands[i] += (target-bands[i])*(target > bands[i] ? attack : release);
            if (bands[i] >= peaks[i]) {
                peaks[i] = bands[i]; peakUntil[i] = now + 115;
            } else if (now >= peakUntil[i] || !receiving) {
                peaks[i] = Math.max(bands[i], peaks[i] - dt*1.15f);
            }
        }
        float volume = receiving ? unit(sample[BANDS]) : 0f;
        float bass = receiving ? unit(sample[BANDS+1]) : 0f;
        baseline = smooth(baseline, bass, dt, .70f);
        boolean onset = receiving && volume > .006f && bass > Math.max(.016f, baseline*1.55f+.004f)
            && bass > previousBass*1.12f+.002f && now-lastBeat >= 180;
        if (onset) { lastBeat=now; beatUntil=now+75; beatSequence++; }
        float beatTarget = receiving && now < beatUntil ? unit(gain*.95f) : 0f;
        pulse = smooth(pulse, beatTarget, dt, beatTarget > pulse ? .04f : .24f);
        previousBass=bass;
        energy = smooth(energy, unit((float)Math.sqrt(volume)*gain), dt, .14f);
        spinSpeed = smooth(spinSpeed, receiving ? 200f : 0f, dt, receiving ? .24f : .12f);
        if (!receiving && spinSpeed < .5f) spinSpeed = 0;
        rotation = (rotation + dt*spinSpeed) % 360f;
        if (receiving) phase = (phase + dt*(.22f + .23f*energy)) % ((float)Math.PI*2);
    }
    private static float coefficient(float dt,float tau) {
        return 1f-(float)Math.exp(-dt/tau);
    }
    private static float smooth(float from, float to, float dt, float tau) {
        return from + (to-from)*coefficient(dt,tau);
    }
    private static float unit(float x) {
        return Float.isFinite(x) ? Math.max(0f, Math.min(1f,x)) : 0f;
    }
}
