import org.fireplay.*;
import java.util.Arrays;

public class PartyLightingTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static void update(PartyLighting l,PartySignal s,PartyEngine e,float[] pcm,boolean receiving,
                       long now,long kick,long hat,long accent,int bpm,int confidence){
        e.update(pcm,receiving,now,accent);
        s.updateEvents(pcm,receiving,now,e.gain,accent,hat,120,e.motion);
        l.update(pcm,receiving,s,e,now,kick,hat,accent,120,bpm,confidence);
        for(float f:new float[]{l.top,l.bottom,l.hatLight,l.bassLight,l.meterLight,l.haloLight})
            check(Float.isFinite(f)&&f>=0&&f<=1,"bounded lighting");
        for(float f:l.meters)check(Float.isFinite(f)&&f>=0&&f<=1,"bounded meter");
    }
    static PartyEngine hype(){
        PartyEngine e=new PartyEngine();
        e.configure(PartyEngine.Atmosphere.HYPE,100,false,PartyEngine.Look.FLUID);
        return e;
    }
    static float angular(float a,float b){return (b-a+360)%360;}
    static float tempoRate(int bpm,int fps){
        PartyTempoClock c=new PartyTempoClock();
        long start=1000, event=-1, interval=Math.round(60000f/bpm);float before=0;
        for(int i=0;i<=fps*8;i++){
            long now=start+Math.round(i*1000f/fps);
            long at=start+((now-start)/interval)*interval;
            event=PartyBeatTimeline.pack(at,PartyBeatTimeline.ACCENT,800);
            c.update(now,true,bpm,950,event,1);
            if(i==fps*7)before=c.angle;
        }
        return angular(before,c.angle);
    }
    public static void main(String[] ignored){
        PartyEngine e=hype();PartySignal s=new PartySignal();PartyLighting l=new PartyLighting();
        float[] pcm=new float[26];pcm[24]=.1f;pcm[25]=.25f;pcm[0]=.70f;
        long now=1000;
        for(int i=0;i<70;i++)update(l,s,e,pcm,true,now+=16,-1,-1,-1,0,0);
        float bass=l.bassLight,hat=l.hatLight;
        check(bass>hat*3,"bass spectrum independently drives lower rail");
        long kick=PartyBeatTimeline.pack(now+16,PartyBeatTimeline.KICK|PartyBeatTimeline.ACCENT,950);
        for(int i=0;i<6;i++)update(l,s,e,pcm,true,now+=16,kick,-1,kick,120,900);
        check(l.bassLight>bass+.3&&Math.abs(l.hatLight-hat)<.025,"real kick brightens only bottom");
        Arrays.fill(pcm,0);pcm[24]=.08f;pcm[22]=.8f;
        for(int i=0;i<70;i++)update(l,s,e,pcm,true,now+=16,-1,-1,-1,0,0);
        bass=l.bassLight;hat=l.hatLight;
        check(hat>bass*3,"high spectrum independently drives upper rail");
        long high=PartyBeatTimeline.pack(now+16,PartyBeatTimeline.HAT,400);
        for(int i=0;i<4;i++)update(l,s,e,pcm,true,now+=16,-1,high,-1,0,0);
        check(l.hatLight>hat+.2&&Math.abs(l.bassLight-bass)<.02,"hat hit brightens only top");
        check(l.meters[22]>.5f&&l.meters[0]==0&&l.meters[21]==0,"pure measured band stays independent");
        boolean[] seen=new boolean[24];
        for(int i=0;i<12;i++)for(boolean right:new boolean[]{false,true}){
            int b=PartyLighting.sideBand(i,right);check(!seen[b],"unique mapped band");seen[b]=true;
        }
        // Independent timeline: the later bass event must not erase a hat.
        PartyBeatTimeline kicks=new PartyBeatTimeline(),hats=new PartyBeatTimeline();
        hats.push(1000,1100,true,0,PartyBeatTimeline.HAT,400);
        kicks.push(1010,1110,true,0,PartyBeatTimeline.KICK,900);
        check(PartyBeatTimeline.time(hats.pollEvent(1120))==1100&&PartyBeatTimeline.time(kicks.pollEvent(1120))==1110,"independent presentation deadlines");
        float fast=tempoRate(120,60),slow=tempoRate(90,60);
        check(Math.abs(fast-90)<2&&Math.abs(slow-67.5)<2,"one Hype revolution per eight beats");
        check(Math.abs(tempoRate(120,30)-fast)<1,"tempo rotation display cadence independent");
        PartyTempoClock c=new PartyTempoClock();
        for(int i=0;i<500;i++)c.update(1000+i*16,true,0,0,-1,1);
        check(c.angle==0,"no invented tempo");
        for(int i=0;i<400;i++){
            long n=10000+i*16;long at=10000+((n-10000)/500)*500;
            c.update(n,true,0,0,PartyBeatTimeline.pack(at,PartyBeatTimeline.ACCENT,800),1);
        }
        check(c.displayedBpm>115&&c.displayedBpm<125,"legacy real accent estimate");
        float paused=c.angle;c.update(17000,false,120,1000,-1,1);check(c.angle==paused,"silence freezes gradient");
        for(int i=0;i<120;i++)update(l,s,e,pcm,false,now+=16,-1,-1,-1,0,0);
        check(l.hatLight<.001&&l.bassLight<.001&&l.meterLight<.001,"silence decays");
        e.configure(PartyEngine.Atmosphere.HYPE,0,false,PartyEngine.Look.FLUID);
        for(int i=0;i<90;i++)update(l,s,e,pcm,true,now+=16,-1,-1,-1,0,0);
        check(l.hatLight<.001&&l.bassLight<.001&&l.meterLight<.001,"zero intensity dark");
        // Palette fixture uses four genuine distinct source colors incl neutral.
        int[] art=new int[1000], expected={0xffef9c2b,0xff2967cf,0xff342620,0xffd3d2cb};
        for(int i=0;i<4;i++)Arrays.fill(art,i*250,(i+1)*250,expected[i]);
        int[] actual=PartyPalette.artworkColors(art);
        check(actual.length==4,"four stops");
        for(int color:expected){boolean found=false;for(int p:actual)found|=p==color;check(found,"faithful source swatch");}
        Arrays.fill(art,0xffbb1919);
        for(int color:PartyPalette.artworkColors(art))check(color==art[0],"solid art never invents hue");
        Arrays.fill(art,0xffaaaaaa);
        for(int color:PartyPalette.artworkColors(art))check(color==art[0],"grayscale stays grayscale");
        check(PartyPalette.artworkColors(null).length==4,"four fallback colors");
        System.out.println("Party Studio PASS: kick/hat isolation, independent bands, tempo and legacy rotation, silence, exactly four source swatches");
    }
}
