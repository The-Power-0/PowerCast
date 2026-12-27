import org.fireplay.PartyEngine;
import org.fireplay.PartyBeatTimeline;
import org.fireplay.PartySignal;

public class PartyEngineTest {
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    static float[] sample(float rms,float bass){
        float[] s=new float[26];s[24]=rms;s[25]=bass;return s;
    }
    static long advance(PartyEngine engine,float[] sample,long now,int seconds,boolean beats){
        long event=-1;
        for(int i=0;i<seconds*30;++i){
            now+=33;
            if(beats&&i%15==0)event=PartyBeatTimeline.pack(now,PartyBeatTimeline.KICK|PartyBeatTimeline.ACCENT,850);
            engine.update(sample,true,now,event);
            check(engine.gain>=0&&engine.gain<=1.25f&&engine.chroma>=0&&engine.chroma<=1&&engine.light>=0&&engine.light<=1&&engine.stage>=0&&engine.stage<=1,"bounded presentation");
        }
        return now;
    }
    public static void main(String[] args){
        PartyEngine e=new PartyEngine();
        float[] loud=sample(.30f,.4f),quiet=sample(.001f,.001f),silent=sample(0,0);
        e.configure(PartyEngine.Atmosphere.LOUNGE,100,false,PartyEngine.Look.FLUID);
        e.reset();long now=advance(e,loud,1000,3,true);float lounge=e.gain;
        check(e.stage==0,"Lounge has no stage lighting");
        e.configure(PartyEngine.Atmosphere.SOCIAL,100,false,PartyEngine.Look.FLUID);
        now=advance(e,loud,now,3,true);float social=e.gain;
        check(e.stage==0,"Social has no stage lighting");
        e.configure(PartyEngine.Atmosphere.HYPE,100,false,PartyEngine.Look.FLUID);
        now=advance(e,loud,now,3,true);
        check(lounge<social&&social<e.gain,"distinct profiles");
        check(e.stage>.95f,"Hype enables the full stage layer");
        e.configure(PartyEngine.Atmosphere.AUTO,100,true,PartyEngine.Look.FLUID);
        e.reset();now=advance(e,quiet,now,20,false);float low=e.mood();
        now=advance(e,loud,now,25,true);float high=e.mood();
        check(high>low+.3f,"adaptive mood follows sustained energy and real attacks");
        now=advance(e,quiet,now,30,false);check(e.mood()<high-.2f,"adaptive mood eases down");
        e.reset();
        now=advance(e,loud,now,44,true);check(e.look()==PartyEngine.Look.FLUID,"no early rotation");
        float old=e.sideShape;
        now=advance(e,loud,now,2,true);
        check(e.look()==PartyEngine.Look.SPECTRUM&&e.sideShape>=old&&e.sideShape<=1,"smooth morph");
        now=advance(e,loud,now,3,true);check(Math.abs(e.sideShape-1)<.001f,"morph converges");
        now=advance(e,silent,now,60,false);check(e.look()==PartyEngine.Look.SPECTRUM,"silence doesn't rotate");
        now=advance(e,loud,now,42,true);check(e.look()==PartyEngine.Look.HALO,"active time rotation");
        e.configure(PartyEngine.Atmosphere.HYPE,0,false,PartyEngine.Look.HALO);
        check(e.gain==0&&e.light==0&&e.chroma==0&&e.motion==0&&e.stage==0,"zero intensity really dark");
        // Eight hours simulated at 30 Hz, bounded outputs and rotating scenes.
        e.configure(PartyEngine.Atmosphere.AUTO,100,true,PartyEngine.Look.FLUID);e.reset();
        now=advance(e,loud,now,8*3600,true);
        check(e.look()!=null&&Float.isFinite(e.mood()),"long session remains finite");
        PartySignal signal=new PartySignal();
        loud[0]=.9f;loud[23]=.8f;
        signal.updateEvents(loud,true,now,0,-1,-1,90,0);
        check(signal.pulse==0&&signal.levels[0]==0&&signal.colors.angle()==0,"zero visible drive");
        System.out.println("Party Engine PASS: profiles, adaptive energy, smooth active-only rotation, zero intensity, eight-hour presentation simulation");
    }
}
