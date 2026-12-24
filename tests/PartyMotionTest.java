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
        signal.reset();
        long now=1000;
        // Quiet sustained material moves an energy-driven palette but is
        // not a fake beat. All 24 real spectrum bands remain independent.
        pcm[0]=.8f;pcm[1]=.7f;pcm[24]=.0004f;pcm[25]=.0003f;
        float angle=signal.colors.angle();
        for(int i=0;i<40;i++)signal.update(pcm,true,now+=16,1,-1);
        check(signal.audible && signal.levels[0]>.60f && signal.levels[23]==0,"quiet bass and real spectrum");
        check(signal.colors.angle()!=angle && signal.colors.beats()==0 && signal.pulse==0 && signal.chromaPulse==0,"audio flow without fake beat");
        angle=signal.colors.angle();
        long beat=now+16;
        signal.update(pcm,true,now+=16,1,beat);
        check(signal.pulse>.95f && signal.chromaPulse==1f && advance(angle,signal.colors.angle())>=35,"immediate chromatic beat");
        check(signal.colors.beats()==1,"one detected beat");
        signal.update(pcm,true,now+=80,1,beat);
        check(signal.chromaPulse==1f,"hold hue approximately 90ms for HDMI sampling");
        signal.update(pcm,true,now+=50,1,beat);
        check(signal.chromaPulse>0f && signal.chromaPulse<1f,"smooth chroma release");
        for(int i=0;i<10;i++)signal.update(pcm,true,now+=16,1,beat);
        check(signal.colors.beats()==1 && signal.pulse==0 && signal.chromaPulse==0,"one event, natural decay");
        pcm[0]=0;pcm[1]=0;pcm[22]=.9f;
        for(int i=0;i<50;i++)signal.update(pcm,true,now+=16,1,beat);
        check(signal.levels[22]>.78f && signal.levels[0]<.02f && signal.levels[23]==0,"individual treble band");
        for(int i=0;i<130;i++)signal.update(pcm,true,now+=16,1,beat);
        check(signal.colors.beats()==1 && signal.chromaPulse==0,"sustained PCM never invents onsets");
        for(int i=0;i<120;i++)signal.update(pcm,false,now+=16,1,-1);
        check(!signal.audible && signal.levels[22]==0 && signal.activity==0 && signal.pulse==0,"idle decay");
        angle=signal.colors.angle();
        for(int i=0;i<130;i++)signal.update(new float[26],true,now+=16,1,-1);
        check(!signal.audible && signal.colors.angle()==angle,"actual silent PCM stops flow");
        signal.update(pcm,true,now+=16,1,now-500);
        check(signal.colors.beats()==1 && signal.pulse==0 && signal.chromaPulse==0,"late event is not replayed");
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

        // Hi-hat detail should move the upper contour without overriding
        // the Govee color cue from a genuine strong kick/snare.
        PartySignal hiphop=new PartySignal();
        long major=PartyBeatTimeline.pack(10000,PartyBeatTimeline.KICK|PartyBeatTimeline.ACCENT,800);
        long hat=PartyBeatTimeline.pack(10050,PartyBeatTimeline.HAT,400);
        hiphop.updateEvents(pcm,true,10000,1,major,-1,150);
        check(hiphop.chromaPulse==1f && hiphop.colors.beats()==1,"strong kick drives Govee");
        hiphop.updateEvents(pcm,true,10050,1,major,hat,150);
        check(hiphop.colors.beats()==1 && hiphop.chromaPulse==1f,"hat does not retrigger or shorten cue");
        hiphop.updateEvents(pcm,true,10145,1,major,hat,150);
        check(hiphop.chromaPulse==1f,"configurable 150ms chroma hold");
        hiphop.updateEvents(pcm,true,10255,1,major,hat,150);
        check(hiphop.chromaPulse==0f,"chroma releases at configured hold plus fade");
        hiphop.reset();
        hiphop.updateEvents(pcm,true,10050,1,-1,hat,90);
        check(hiphop.chromaPulse==0f && hiphop.colors.beats()==0,"hat only moves side band");
        queue.clear();
        queue.push(1000,1250,true,-25,PartyBeatTimeline.SNARE|PartyBeatTimeline.ACCENT,750);
        long packed=queue.pollEvent(1225);
        check(PartyBeatTimeline.time(packed)==1225 && PartyBeatTimeline.kind(packed)==10
            && Math.abs(PartyBeatTimeline.strength(packed)-.75f)<.001f,"typed onset metadata retains playout deadline");

        for(int h:new int[]{720,1080,2160}) {
            float t=VisualizerGeometry.partyRing(h*16/9,h);
            for(int i=0;i<=100;i++){
                float level=i*.01f;
                check(VisualizerGeometry.partyBeatDepth(t,level)<=t+.001f,"top/bottom within safe border");
                check(VisualizerGeometry.partySideWidth(t,level)<=t+.001f,"side profile within safe border");
                float[] levels=new float[24];levels[i%24]=level;
                for(int j=0;j<24;j++){
                    float d=VisualizerGeometry.partyProfileWidth(t,levels,j);
                    check(d>=VisualizerGeometry.partyBase(t)-.001f && d<=t+.001f,"fluid control point inside safe ring");
                }
            }
        }
        check(VisualizerPacer.activityHoldMs(0)>=350 && VisualizerPacer.activityHoldMs(2)>=500,"bursty output tolerance");

        VinylSpinClock spin=new VinylSpinClock();
        long start=1_000_000_000L;
        float previous=spin.step(start,true);
        for(int i=1;i<=180;i++){
            float spinAngle=spin.step(start+i*1_000_000_000L/60,true);
            if(i>100)check(Math.abs(advance(previous,spinAngle)-200f/60)<.002,"continuous 60Hz record motion");
            previous=spinAngle;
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
        System.out.println("Party and Vinyl motion: PASS (quiet audio, real beat timestamps, long chroma hold, smooth release, 24-band fluid profile, silence, bounded edges, burst tolerance, display-clock RPM)");
    }
}
