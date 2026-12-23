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
        require(d.beatSequence==1,"one event per onset");
        for(int i=0;i<25;i++) d.update(values,true,time+=42,1);
        require(d.beatSequence==1,"steady tone no additional beat event");
        require(d.pulse<burst*.15f, "steady bass not repeated beat");
        float ro=d.rotation, en=d.energy;
        for(int i=0;i<25;i++) d.update(values,false,time+=42,1);
        require(d.rotation!=ro && d.energy<en*.02f && d.bands[2]<.02f && d.peaks[2]<.02f,
            "natural coast and decay");
        float stopped=d.rotation;
        d.update(values,false,time+=42,1);
        require(d.rotation==stopped,"record settles after pause");
        d.reset(); d.update(values,true,time+=100,1);
        require(d.bands[2]>0,"resume");
        d.reset(); d.update(values,true,time+=100,.25f);
        require(d.bands[2]<.25f,"reactivity");
        d.reset(); d.update(values,true,time+=100,2f);
        require(d.bands[2]<=1f && d.pulse<=1f,"bounded intensity");
        d.reset();
        d.update(values,true,time+=16,1);
        float peak=d.peaks[2];
        values[2]=0;
        d.update(values,true,time+=16,1);
        require(d.peaks[2]>=peak && d.peaks[2]>d.bands[2],"peak hold");
        for(int i=0;i<70;i++) d.update(values,true,time+=16,1);
        require(d.peaks[2]<.02f,"peak decay");
        // Both render rates converge to similar motion and envelope, despite
        // independent data cadence; no frame-count-based rotation or release.
        values[2]=.85f;
        VisualizerDynamics low=new VisualizerDynamics(), high=new VisualizerDynamics();
        long start=10000;
        for(int i=0;i<=30;i++) low.update(values,true,start+i*1000L/30,1);
        for(int i=0;i<=60;i++) high.update(values,true,start+i*1000L/60,1);
        require(Math.abs(low.bands[2]-high.bands[2])<.01f &&
            Math.abs(low.energy-high.energy)<.01f &&
            Math.abs(low.rotation-high.rotation)<7f,"frame-rate independent motion");
        System.out.println("PowerCast visualizer dynamics: PASS (onset, steady tone, coast, peak hold, frame-rate independence, settings)");
    }
}
