import org.fireplay.PartySignal;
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
        // Very quiet but real audio should move the hue and the correct bands.
        pcm[0]=.8f;pcm[1]=.7f;pcm[24]=.0004f;pcm[25]=.0003f;
        for(int i=0;i<40;i++)signal.update(pcm,true,now+=16,1);
        check(signal.audible && signal.levels[0]>.60f && signal.levels[11]==0,"quiet bass and real spectral bands");
        float hue=signal.colors.hue();
        pcm[25]=.003f;pcm[24]=.003f;
        signal.update(pcm,true,now+=16,1);
        check(signal.pulse>.95f,"relative bass onset");
        for(int i=0;i<12;i++)signal.update(pcm,true,now+=16,1);
        check(advance(hue,signal.colors.hue())>80,"hue changes on beat");
        pcm[0]=0;pcm[1]=0;pcm[22]=.9f;
        for(int i=0;i<50;i++)signal.update(pcm,true,now+=16,1);
        check(signal.levels[11]>.78f && signal.levels[0]<.02f,"treble moves opposite end");
        // Sustained quiet program may still move; silence does not.
        hue=signal.colors.hue();for(int i=0;i<130;i++)signal.update(pcm,true,now+=16,1);
        check(advance(hue,signal.colors.hue())>70,"sustained audio color progression");
        for(int i=0;i<120;i++)signal.update(pcm,false,now+=16,1);
        check(!signal.audible && signal.levels[11]==0 && signal.pulse==0,"idle decay");
        hue=signal.colors.hue(); for(int i=0;i<130;i++)signal.update(new float[26],true,now+=16,1);
        check(!signal.audible && signal.colors.hue()==hue,"actual silent PCM holds hue");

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
        System.out.println("Party and Vinyl motion: PASS (quiet audio, beat chroma, frequency bands, silence, bounded edges, burst tolerance, display-clock RPM)");
    }
}
