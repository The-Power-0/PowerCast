package org.fireplay;

import java.util.Arrays;

/** Frame-rate independent smoothing and bass-onset detection; audio is never modified. */
public final class VisualizerDynamics {
    public static final int BANDS = 24;
    public static final int VALUES = 26;
    public final float[] bands = new float[BANDS];
    public float energy, pulse, rotation, phase;
    private float baseline, previousBass;
    private long lastTime = -1, lastBeat = -1000;

    public void reset() {
        Arrays.fill(bands, 0f);
        energy = pulse = rotation = phase = baseline = previousBass = 0;
        lastTime = -1;
        lastBeat = -1000;
    }
    public void update(float[] sample, boolean receiving, long now, float intensity) {
        float dt = lastTime < 0 ? 1f/24 : Math.max(0.001f, Math.min(.15f, (now-lastTime)/1000f));
        lastTime = now;
        float gain = Math.max(0f, Math.min(2f, intensity));
        for (int i=0; i<BANDS; i++) {
            float target = receiving ? unit(sample[i] * gain) : 0f;
            bands[i] = smooth(bands[i], target, dt, target > bands[i] ? .055f : .20f);
        }
        float volume = receiving ? unit(sample[BANDS]) : 0f;
        float bass = receiving ? unit(sample[BANDS+1]) : 0f;
        baseline = smooth(baseline, bass, dt, .70f);
        // Adaptive onset threshold, spectral bass energy, minimum spacing;
        // continuous tones do not repeatedly trigger beats.
        boolean onset = receiving && volume > .006f && bass > Math.max(.016f, baseline*1.55f+.004f)
            && bass > previousBass*1.12f+.002f && now-lastBeat >= 180;
        if (onset) lastBeat=now;
        pulse = smooth(pulse, onset ? unit(gain*.95f) : 0f, dt, onset ? .065f : .30f);
        previousBass=bass;
        energy = smooth(energy, unit((float)Math.sqrt(volume)*gain), dt, .14f);
        if (receiving) {
            rotation = (rotation + dt*200f) % 360f; // 33 1/3 rpm
            phase = (phase + dt*(.20f + .18f*energy)) % ((float)Math.PI*2);
        }
    }
    private static float smooth(float from, float to, float dt, float tau) {
        return from + (to-from)*(1f-(float)Math.exp(-dt/tau));
    }
    private static float unit(float x) {
        return Float.isFinite(x) ? Math.max(0f, Math.min(1f,x)) : 0f;
    }
}
