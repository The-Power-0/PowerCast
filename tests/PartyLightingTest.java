import org.fireplay.*;
public class PartyLightingTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static void update(PartyLighting l,PartySignal s,PartyEngine e,float[] pcm,long now,long event,int count){
        e.update(pcm,true,now,event);
        s.updateEvents(pcm,true,now,e.gain,event,-1,120,e.motion);
        l.update(s,e,now,count);
        for(float f:new float[]{l.top,l.bottom,l.left,l.right,l.level})check(Float.isFinite(f)&&f>=0&&f<=1,"bounded light field");
        check(l.phase>=0&&l.phase<count,"bounded palette phase");
    }
    public static void main(String[] ignored){
        PartyEngine e=new PartyEngine();
        e.configure(PartyEngine.Atmosphere.HYPE,100,false,PartyEngine.Look.FLUID);
        PartySignal s=new PartySignal(); PartyLighting l=new PartyLighting();
        float[] pcm=new float[26];pcm[24]=.2f;pcm[25]=.5f;pcm[0]=.85f;
        long now=1000;
        for(int i=0;i<90;i++)update(l,s,e,pcm,now+=16,-1,3);
        float baseline=l.level;
        check(l.phase==0,"sustained audio never cycles palette");
        long beat=PartyBeatTimeline.pack(now+16,PartyBeatTimeline.KICK|PartyBeatTimeline.ACCENT,1000);
        update(l,s,e,pcm,now+=16,beat,3);
        check(l.phase>0&&l.phase<1,"attack starts eased chromatic transition");
        for(int i=0;i<6;i++)update(l,s,e,pcm,now+=16,beat,3);
        check(l.level>baseline*2&&l.bottom>l.top,"strong broad beat cue and kick weighting");
        for(int i=0;i<30;i++)update(l,s,e,pcm,now+=16,beat,3);
        check(Math.abs(l.phase-1)<.01&&Math.abs(l.level-baseline)<.03,"settles on next real artwork hue");
        for(int j=0;j<30;j++){
            beat=PartyBeatTimeline.pack(now+16,PartyBeatTimeline.SNARE|PartyBeatTimeline.ACCENT,900);
            for(int i=0;i<24;i++)update(l,s,e,pcm,now+=16,beat,3);
        }
        check(l.swatch(0,3)==1,"palette wraps without drift");
        l.reset(s.colors.beats());update(l,s,e,pcm,now+=16,beat,1);
        check(l.phase==0,"monochrome stays monochrome; artwork reset does not replay accents");
        e.configure(PartyEngine.Atmosphere.HYPE,0,false,PartyEngine.Look.FLUID);
        for(int i=0;i<90;i++)update(l,s,e,pcm,now+=16,-1,1);
        check(l.level<.0001,"zero intensity black");
        System.out.println("Party Lighting PASS: faithful swatches, real onset transition, broad pulse contrast, safe bounds, monochrome and zero intensity");
    }
}
