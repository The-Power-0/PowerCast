package org.fireplay;

/**
 * Hosting presentation policy, driven by the existing delayed PCM snapshot
 * and timestamped onset stream. UI-thread only; fixed storage, no timers,
 * allocations, audio changes or fabricated beats. Idle time never advances
 * the rotation, and an interrupted render cannot jump a scene.
 */
public final class PartyEngine {
    public enum Atmosphere { LOUNGE, SOCIAL, HYPE, AUTO }
    public enum Look { FLUID, SPECTRUM, HALO }

    private static final Look[] LOOKS = Look.values();
    private static final long ROTATE_MS = 45000;
    private static final long TRANSITION_MS = 2000;
    private Atmosphere atmosphere = Atmosphere.SOCIAL;
    private Look selected = Look.FLUID;
    private boolean rotate = true;
    private float intensity = 1f;
    private long last = -1, lastOnset = -1, activeMs;
    private float energy, rhythm, adaptive = .52f;
    private float mood = .52f;
    private Look from = Look.FLUID, to = Look.FLUID;
    private float blend = 1f;

    // Smoothed output controls. Hype is still a colored contour, never a
    // full-screen white strobe. All geometry stays inside the original rim.
    public float gain, chroma, motion, light, sideShape, horizontalShape, meterDetail, haloMix, stage;
    public float energyLevel() { return energy; }
    public Look look() { return to; }
    public float mood() { return mood; }

    public PartyEngine() { reset(); }

    public void configure(Atmosphere next, int percent, boolean rotation, Look look) {
        atmosphere = next;
        intensity = clamp(percent / 100f);
        if (rotate != rotation || selected != look) {
            activeMs = 0;
            from = to;
            to = look;
            blend = from == to || energy < .005f ? 1f : 0f;
        }
        rotate = rotation;
        selected = look;
        if(last<0 || energy<.005f)mood=targetMood();
        output();
    }

    public void reset() {
        last = lastOnset = -1;
        activeMs = 0;
        energy = rhythm = 0;
        adaptive = .52f;
        mood = targetMood();
        from = to = selected;
        blend = 1f;
        output();
    }

    public void update(float[] samples, boolean receiving, long now, long event) {
        long deltaMs = last < 0 ? 0 : Math.max(0, Math.min(250, now-last));
        last = now;
        float dt = deltaMs * .001f;
        float rms = receiving ? clamp(samples[24]) : 0f;
        float bass = receiving ? clamp(samples[25]) : 0f;
        boolean audible = rms > .00015f;
        long onset = PartyBeatTimeline.time(event);
        if (onset < 0) lastOnset = -1;
        if (onset > lastOnset && onset <= now) {
            lastOnset = onset;
            if (now-onset <= 180 && receiving) rhythm = clamp(rhythm + .18f);
        }
        rhythm *= (float)Math.exp(-dt / 1.4f);
        // RMS is linear amplitude. Bass contributes without treating
        // a sustained 808 or loud mastered track as repeated beat events.
        float target = audible ? clamp(.80f*(float)Math.sqrt(rms)*2f
                + .20f*(float)Math.sqrt(bass)) : 0f;
        energy = smooth(energy, target, dt, target > energy ? .8f : 2.2f);
        // Slowly adapt across sections; quiet breaks settle rather than
        // briefly jumping profiles on each individual drum attack.
        float wanted = clamp(.12f + .63f*energy + .35f*rhythm);
        adaptive = smooth(adaptive, wanted, dt, wanted > adaptive ? 4f : 7f);
        mood = smooth(mood, targetMood(), dt, atmosphere == Atmosphere.AUTO ? 2f : .35f);

        if (audible) {
            if (rotate) {
                activeMs += deltaMs;
                if (activeMs >= ROTATE_MS) {
                    activeMs %= ROTATE_MS;
                    from = to;
                    to = LOOKS[(to.ordinal()+1)%LOOKS.length];
                    blend = 0f;
                }
            }
            if (blend < 1f) blend = Math.min(1f, blend + deltaMs/(float)TRANSITION_MS);
        }
        output();
    }

    private float targetMood() {
        switch (atmosphere) {
            case LOUNGE: return .12f;
            case SOCIAL: return .52f;
            case HYPE: return 1f;
            default: return adaptive;
        }
    }

    private void output() {
        gain = intensity * (.26f + .99f*mood);
        chroma = intensity * (.08f + .82f*mood);
        motion = intensity * (.12f + .88f*mood);
        light = intensity * (.36f + .64f*mood);
        // A separate Hype-only presentation layer. Auto can grow into it
        // as its energy estimate rises; Social/Lounge keep the clean rim.
        float stageMood=clamp((mood-.56f)/.44f);
        stage=intensity*stageMood*stageMood*(3f-2f*stageMood);
        float eased = blend*blend*(3f-2f*blend);
        sideShape = mix(side(from), side(to), eased);
        horizontalShape = mix(horizontal(from), horizontal(to), eased);
        meterDetail=mix(from==Look.SPECTRUM?1f:0f,to==Look.SPECTRUM?1f:0f,eased);
        haloMix=mix(from==Look.HALO?1f:0f,to==Look.HALO?1f:0f,eased);
    }

    private static float side(Look look) {
        switch(look) { case SPECTRUM: return 1f; case HALO: return .20f; default: return .78f; }
    }
    private static float horizontal(Look look) {
        switch(look) { case SPECTRUM: return .45f; case HALO: return .30f; default: return 1f; }
    }
    private static float mix(float a,float b,float t){return a+(b-a)*t;}
    private static float smooth(float a,float b,float dt,float tau){return a+(b-a)*(1f-(float)Math.exp(-dt/tau));}
    private static float clamp(float f){return Float.isFinite(f)?Math.max(0f,Math.min(1f,f)):0f;}
}
