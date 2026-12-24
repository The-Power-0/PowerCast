package org.fireplay;

/** Fixed-size worker-owned history; no per-frame allocations or delayed UI tasks. */
public final class VisualizerDelay {
    private static final int CAPACITY = 64; // > 1 second at the maximum 30 FPS.
    private final float[][] samples = new float[CAPACITY][VisualizerDynamics.VALUES];
    private final long[] due = new long[CAPACITY];
    private int head, count;

    public void clear() { head = count = 0; }

    public void push(float[] frame, long now, int delayMs) {
        pushAt(frame, now + Math.max(0, Math.min(1000, delayMs)));
    }
    public void pushAt(float[] frame, long deadline) {
        if (count > 0) {
            // Changes in audio buffer estimate must not reorder visual frames.
            deadline = Math.max(deadline, due[(head + count - 1) % CAPACITY]);
        }
        if (count == CAPACITY) {
            head = (head + 1) % CAPACITY;
            count--;
        }
        int tail = (head + count) % CAPACITY;
        System.arraycopy(frame, 0, samples[tail], 0, VisualizerDynamics.VALUES);
        due[tail] = deadline;
        count++;
    }

    /** Consume only the newest frame due at this instant; drop obsolete ones. */
    public boolean poll(long now, float[] into) {
        int latest = -1;
        while (count > 0 && due[head] <= now) {
            latest = head;
            head = (head + 1) % CAPACITY;
            count--;
        }
        if (latest < 0) return false;
        System.arraycopy(samples[latest], 0, into, 0, VisualizerDynamics.VALUES);
        return true;
    }
}
