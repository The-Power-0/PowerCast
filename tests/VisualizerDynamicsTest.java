import org.fireplay.VisualizerDynamics;

public final class VisualizerDynamicsTest {
    static void require(boolean condition,String message) { if(!condition) throw new AssertionError(message); }
    public static void main(String[] args) {
        VisualizerDynamics d=new VisualizerDynamics();
        float[] values=new float[VisualizerDynamics.VALUES];
        long time=1000;
        d.update(values,false,time,1);
        require(d.rotation==0 && d.energy==0 && d.pulse==0,"idle");
        values[2]=.85f; values[24]=.35f; values[25]=.65f;
        d.update(values,true,time+=42,1);
        require(d.bands[2]>.2f && d.pulse>.2f && d.rotation>0, "bass onset");
        float burst=d.pulse;
        for(int i=0;i<25;i++) d.update(values,true,time+=42,1);
        require(d.pulse<burst*.15f, "steady bass not repeated beat");
        float ro=d.rotation, en=d.energy;
        for(int i=0;i<25;i++) d.update(values,false,time+=42,1);
        require(d.rotation==ro && d.energy<en*.02f && d.bands[2]<.02f,"pause and decay");
        d.reset(); d.update(values,true,time+=100,1);
        require(d.bands[2]>0,"resume");
        d.reset(); d.update(values,true,time+=100,.25f);
        require(d.bands[2]<.25f,"reactivity");
        d.reset(); d.update(values,true,time+=100,2f);
        require(d.bands[2]<=1f && d.pulse<=1f,"bounded intensity");
        System.out.println("PowerCast visualizer dynamics: PASS (onset, steady tone, pause, settings)");
    }
}
