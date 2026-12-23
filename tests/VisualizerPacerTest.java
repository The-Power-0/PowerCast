import org.fireplay.VisualizerPacer;
import org.fireplay.VisualizerGeometry;

public final class VisualizerPacerTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static int frames(int requested, int hz, int seconds) {
        VisualizerPacer pacer = new VisualizerPacer(requested,hz);
        int rendered = 0;
        for (int i=0;i<hz*seconds;i++)
            if (pacer.frame(1_000_000_000L + i*1_000_000_000L/hz)) rendered++;
        return rendered;
    }
    public static void main(String[] ignored) {
        for (int fps : new int[]{15,24,30,45,60}) {
            int count = frames(fps,60,10);
            check(Math.abs(count-fps*10)<=1,"60 Hz display pacing: "+fps+" -> "+count);
        }
        check(frames(60,30,5)==150,"physical 30Hz cap");
        check(Math.abs(frames(60,90,10)-600)<=1,"90 Hz display caps to 60");
        check(frames(VisualizerPacer.AUTO,60,5)==300,"auto 60 stable");
        VisualizerPacer auto = new VisualizerPacer(0,60);
        long time=1_000_000_000L;
        for(int i=0;i<65;i++) { auto.frame(time); time+=33_333_334L; }
        check(auto.rate()==45,"sustained missed vsync: adaptive step down");
        for(int i=0;i<65;i++) { auto.frame(time); time+=33_333_334L; }
        check(auto.rate()==30,"continued pressure: second step down");
        for(int i=0;i<800;i++) { auto.frame(time); time+=16_666_667L; }
        check(auto.rate()==45,"slow recovery after healthy windows");
        auto.sleep();
        check(auto.frame(time+9_000_000_000L),"wake immediately without backlog");
        check(auto.rate()==45,"sleep retains safe rate");
        check(VisualizerPacer.analysisRate(60,0)==30 &&
            VisualizerPacer.analysisRate(0,1)==30 &&
            VisualizerPacer.analysisRate(60,2)==20 &&
            VisualizerPacer.analysisRate(15,0)==15,"independent FFT/activity rates");
        for(int[] dims:new int[][]{{1280,720},{1920,1080},{3840,2160}}) {
            int band=VisualizerGeometry.partyRing(dims[0],dims[1]);
            int innerWidth=dims[0]-2*band, innerHeight=dims[1]-2*band;
            int cover=VisualizerGeometry.partyCover(innerWidth,innerHeight);
            check(band>=dims[1]*.095 && band<=dims[1]*.105,"thick edge");
            check(cover>0 && cover<=innerHeight*.44 && cover<=innerWidth*.35,"center art fits");
        }
        System.out.println("PowerCast visualizer pacing: PASS (15/24/30/45/60, display cap, adaptive down/up, idle wake, independent sampling, party geometry)");
    }
}
