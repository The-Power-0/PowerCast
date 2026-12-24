import org.fireplay.PartySignal;
import org.fireplay.PartyBeatTimeline;
import org.fireplay.VinylSpinClock;
import org.fireplay.VisualizerGeometry;
import org.fireplay.VisualizerPacer;

public class PartyMotionTest {
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    static float advance(float from,float to){return (to-from+360)%360;}
    public static void main(String[] ignored){
        float[] pcm=new float[26];
        PartySignal signal=new PartySignal();
        signal.reset(347);
        long now=1000;
        // Quiet sustained material is not a fake beat and has real spectral energy.
        pcm[0]=.8f;pcm[1]=.7f;pcm[24]=.0004f;pcm[25]=.0003f;
        float hue=signal.colors.hue();
        for(int i=0;i<40;i++)signal.update(pcm,true,now+=16,1,-1);
        check(signal.audible && signal.levels[0]>.60f && signal.levels[7]==0,"quiet bass and real spectrum");
        check(signal.colors.hue()==hue && signal.pulse==0,"no timer-driven beats");
        long beat=now+16;
        signal.update(pcm,true,now+=16,1,beat);
        check(signal.pulse>.95f && signal.colors.hue()!=hue,"instant chromatic beat");
        hue=signal.colors.hue();
        for(int i=0;i<12;i++)signal.update(pcm,true,now+=16,1,beat);
        check(signal.colors.hue()==hue && signal.pulse==0,"one event one color, natural decay");
        pcm[0]=0;pcm[1]=0;pcm[22]=.9f;
        for(int i=0;i<50;i++)signal.update(pcm,true,now+=16,1,beat);
        check(signal.levels[7]>.78f && signal.levels[0]<.02f,"treble moves opposite end");
        for(int i=0;i<130;i++)signal.update(pcm,true,now+=16,1,beat);
        check(signal.colors.hue()==hue,"sustained PCM holds hue");
        for(int i=0;i<120;i++)signal.update(pcm,false,now+=16,1,-1);
        check(!signal.audible && signal.levels[7]==0 && signal.pulse==0,"idle decay");
        for(int i=0;i<130;i++)signal.update(new float[26],true,now+=16,1,-1);
        check(!signal.audible && signal.colors.hue()==hue,"actual silent PCM holds hue");
        signal.update(pcm,true,now+=16,1,now-500);
        check(signal.colors.hue()==hue && signal.pulse==0,"late event is not replayed");
        PartyBeatTimeline queue=new PartyBeatTimeline();
        queue.push(1000,1250,true,-25);
        queue.push(1200,1450,true,-25);
        check(queue.poll(1200)==-1 && queue.next()==1225,"advance trim uses playout time");
        check(queue.poll(1225)==1225 && queue.next()==1425,"event survives spectrum replacement");
        check(queue.poll(1424)==1225 && queue.poll(1425)==1425,"independent exact deadline");
        queue.clear();
        queue.push(1500,1800,false,25);
        check(queue.poll(1524)==-1 && queue.poll(1525)==1525,"manual timing");
        queue.clear(); check(queue.poll(3000)==-1 && queue.next()==-1,"flush removes future events");

        for(int h:new int[]{720,1080,2160}) {
            float t=VisualizerGeometry.partyRing(h*16/9,h);
            for(int i=0;i<=100;i++){
                float level=i*.01f;
                check(VisualizerGeometry.partyBeatDepth(t,level)<=t+.001f,"top/bottom within safe border");
                check(VisualizerGeometry.partySideWidth(t,level)<=t+.001f,"side meters within safe border");
            }
        }
        check(VisualizerPacer.activityHoldMs(0)>=350 && VisualizerPacer.activityHoldMs(2)>=500,"bursty output tolerance");

        VinylSpinClock spin=new VinylSpinClock();
        long start=1_000_000_000L;
        float previous=spin.step(start,true);
        for(int i=1;i<=180;i++){
            float angle=spin.step(start+i*1_000_000_000L/60,true);
            if(i>100)check(Math.abs(advance(previous,angle)-200f/60)<.002,"continuous 60Hz record motion");
            previous=angle;
        }
        VinylSpinClock low=new VinylSpinClock(), high=new VinylSpinClock();
        low.step(start,true);high.step(start,true);
        float a=0,b=0;
        for(int i=1;i<=30;i++)a=low.step(start+i*1_000_000_000L/30,true);
        for(int i=1;i<=60;i++)b=high.step(start+i*1_000_000_000L/60,true);
        check(Math.abs(a-b)<.002f,"same angle at 30 and 60 FPS");
        long end=start+3_000_000_000L;
        float skipped=spin.step(end+100_000_000L,true);
        check(Math.abs(advance(previous,skipped)-20)<.003,"missed frames advance at real-time speed");
        for(int i=1;i<=120;i++)spin.step(end+100_000_000L+i*1_000_000_000L/60,false);
        float stopped=spin.step(end+2_150_000_000L,false);
        check(spin.step(end+2_200_000_000L,false)==stopped,"coast settles");
        System.out.println("Party and Vinyl motion: PASS (quiet audio, real beat timestamps, no timer beats, frequency bands, silence, bounded edges, burst tolerance, display-clock RPM)");
    }
}
