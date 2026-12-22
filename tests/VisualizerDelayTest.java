import org.fireplay.VisualizerDelay;
import org.fireplay.VisualizerDynamics;

public class VisualizerDelayTest {
    static void check(boolean x, String message) { if (!x) throw new AssertionError(message); }
    public static void main(String[] ignored) {
        VisualizerDelay d = new VisualizerDelay();
        float[] in = new float[VisualizerDynamics.VALUES], out = in.clone();
        in[0] = 1;
        d.push(in, 100, 250);
        in[0] = 2; // History copies instead of referencing the mutable input.
        check(!d.poll(349, out), "not early");
        check(d.poll(350, out) && out[0] == 1, "exact deadline, copied");
        check(!d.poll(350, out), "consume once");
        d.push(in, 400, 200);
        in[0] = 3;
        d.push(in, 450, 0);
        check(!d.poll(500, out), "decreasing delay cannot reorder");
        check(d.poll(600, out) && out[0] == 3, "latest due wins");
        d.push(in, 700, 100);
        d.clear();
        check(!d.poll(900, out), "flush invalidates history");
        d.push(in, 1000, -123);
        check(d.poll(1000, out), "negative delay clamped");
        d.push(in, 1100, 50000);
        check(!d.poll(2099, out) && d.poll(2100, out), "delay bounded");
        for (int i=0;i<100;i++) { in[0]=i; d.push(in,3000+i,1000); }
        check(!d.poll(4035, out), "overflow drops oldest history");
        check(d.poll(4036, out) && out[0] == 36, "first retained");
        check(d.poll(5000, out) && out[0] == 99, "latest retained");
        System.out.println("PowerCast visualizer timing: PASS (delay, bounded history, ordering, reset)");
    }
}
