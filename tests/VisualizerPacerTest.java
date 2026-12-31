import org.fireplay.VisualizerPacer;
import org.fireplay.PlaybackGuard;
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
        PlaybackGuard guard=new PlaybackGuard();
        check(guard.observe(true,10,20,0)==60,"baseline is not a fault");
        check(guard.observe(true,11,20,0)==30,"xrun caps manual and auto rendering");
        check(guard.observe(true,11,21,0)==24,"repeat audio pressure");
        check(guard.observe(true,11,21,1)==15,"persistent pressure");
        check(guard.observe(false,12,21,1)==15,"idle does not count as recovery");
        check(guard.observe(true,0,0,0)==15,"counter reset is baseline");
        for(int i=0;i<14;i++)check(guard.observe(true,0,0,0)==15,"no early recovery");
        check(guard.observe(true,0,0,0)==24,"slow recovery");
        PlaybackGuard stable = new PlaybackGuard(30);
        check(stable.observe(true,0,0,0)==30,"stability baseline");
        check(stable.observe(true,1,0,0)==24,"first fault reduces workload");
        check(stable.observe(true,2,0,0)==15,"second fault reduces workload further");
        for(int i=0;i<30;i++)stable.observe(true,2,0,0);
        check(stable.cap()==30,"recovery respects stability ceiling");
        PlaybackGuard party=new PlaybackGuard(60,60);
        check(party.observe(true,0,0,0)==60,"Party starts at full supported cadence");
        check(party.observe(true,1,0,0)==30,"audio fault immediately restores proven cap");
        for(int i=0;i<14;i++)check(party.observe(true,1,0,0)==30,"no premature recovery");
        check(party.observe(true,1,0,0)==60,"healthy audio recovers 60 Hz");
        PlaybackGuard fastRecovery=new PlaybackGuard(60,60,4);
        fastRecovery.observe(true,0,0,0);
        check(fastRecovery.observe(true,1,0,0)==30,"Party fault immediate cap");
        for(int i=0;i<3;i++)check(fastRecovery.observe(true,1,0,0)==30,"short isolated fault recovery bounded");
        check(fastRecovery.observe(true,1,0,0)==60,"Party promptly retries 60");
        VisualizerPacer silky=new VisualizerPacer(60,60,60,true);
        long jitter=1_000_000_000L;
        for(int i=0;i<600;i++){
            check(silky.frame(jitter),"never skip available full-refresh vsync");
            jitter+=i%2==0?14_666_667L:18_666_667L;
        }
        VisualizerPacer responsive=new VisualizerPacer(0,60,60,true);
        time=1_000_000_000L;
        for(int i=0;i<65;i++){responsive.frame(time);time+=33_333_334L;}
        check(responsive.rate()==60 && responsive.reducedDetail(),"sustained misses first reduce detail at full refresh");
        for(int i=0;i<65;i++){responsive.frame(time);time+=33_333_334L;}
        check(responsive.rate()==30 && responsive.reducedDetail(),"continued misses choose even half-refresh");
        check(responsive.limitReason().equals("display callback pressure"),"explicit reason");
        for(int i=0;i<420;i++){responsive.frame(time);time+=16_666_667L;}
        check(responsive.rate()==60 && responsive.reducedDetail(),"recover full refresh before detail");
        for(int i=0;i<420;i++){responsive.frame(time);time+=16_666_667L;}
        check(responsive.rate()==60 && !responsive.reducedDetail(),"stable full-detail recovery");
        responsive.setPlaybackCap(24);
        check(responsive.rate()==24 && responsive.reducedDetail() && responsive.limitReason().equals("audio protection"),"audio fault cap remains immediate");
        responsive.setPlaybackCap(60);
        check(responsive.rate()==60,"audio guard recovery restores full cadence");
        VisualizerPacer safe=new VisualizerPacer(0,60,30);
        check(safe.rate()==30,"auto respects ceiling");
        VisualizerPacer manual=new VisualizerPacer(60,60);
        manual.setPlaybackCap(24);
        int capped=0;for(int i=0;i<600;i++)if(manual.frame(1_000_000_000L+i*1_000_000_000L/60))capped++;
        check(capped==240,"manual 60 obeys audio priority");
        manual.setPlaybackCap(60);check(manual.rate()==60,"manual preference retained");
        for(int[] dims:new int[][]{{1280,720},{1920,1080},{3840,2160}}) {
            int band=VisualizerGeometry.partyRing(dims[0],dims[1]);
            int insetX=VisualizerGeometry.partyHorizontalInset(dims[0],dims[1]);
            int insetY=VisualizerGeometry.partyVerticalInset(dims[0],dims[1]);
            int innerWidth=dims[0]-2*insetX, innerHeight=dims[1]-insetY-VisualizerGeometry.partyBottomInset(dims[0],dims[1]);
            int cover=VisualizerGeometry.partyCover(innerWidth,innerHeight);
            int textWidth=innerWidth-cover-VisualizerGeometry.partyGap(innerWidth);
            check(insetX>=band && insetY>=band,"safe edge insets");
            check(VisualizerGeometry.partyBottomInset(dims[0],dims[1])>=dims[1]*.269,"lower spectrum reserved");
            check(band>=dims[1]*.149 && band<=dims[1]*.151,"bounded perimeter");
            check(cover>=dims[0]*.25 && cover<=dims[0]*.30,"showcase artwork occupies a suitably large central width");
            check(cover<=innerHeight*.87 && textWidth>=dims[0]*.35,"center art and text fit");
            check(VisualizerGeometry.partyTitleSize(innerWidth,innerHeight)>=dims[0]*.039,"large legible showcase typography");
        }
        System.out.println("PowerCast visualizer pacing: PASS (15/24/30/45/60, display cap, adaptive down/up, idle wake, independent sampling, party geometry)");
    }
}

