import org.fireplay.*;
public class PartyEdgeTest {
    static void check(boolean c,String s){if(!c)throw new AssertionError(s);}
    public static void main(String[] args){
        PartyEdgePalette p=new PartyEdgePalette();
        int[] swatches={0xffff0000,0xff00ff00,0xff0000ff,0xffffff00};
        p.rebuild(swatches);
        for(int i=0;i<4;i++)check(p.color(i*256,0,1)==swatches[i],"actual source gradient stop");
        check(p.color(0,256,1)==swatches[3],"rotation direction");
        check(p.color(0,0,0)==0xff000000,"zero intensity opaque black");
        check(p.color(0,0,1)==p.color(0,PartyEdgePalette.rotation(360),1),"seamless sweep wrap");
        check(PartyEdgePalette.railGain(0,1,0)==0,"silence no generated rail");
        check(PartyEdgePalette.railGain(1,0,0)==0,"zero intensity no light");
        check(PartyEdgePalette.railGain(1,1,.8f)>.9f,"visible saturation on real hit");
        check(PartyEdgePalette.railGain(1,1,0)>.15f,"base floor tracks audio activity");
        check(PartyEdgePalette.sideGain(1,1)>PartyEdgePalette.sideGain(1,0)*5,"independent side luminance");
        for(int h:new int[]{720,1080,2160}){
            int w=h*16/9,t=VisualizerGeometry.partyRing(w,h);
            float slot=(h-2*t)/12f, baseline=VisualizerGeometry.goveeSpectrumBaseline(h,t);
            check(VisualizerGeometry.goveeRailDepth(t,0)>=h*.08f,"HDMI floor rail samples at least 8% screen height");
            check(VisualizerGeometry.goveeRailDepth(t,1)>=h*.149f,"full depth real hit");
            check(VisualizerGeometry.goveeSideDepth(t,0)>=w*.036f,"side base width not hairline");
            check(VisualizerGeometry.goveeSideDepth(t,1)<=t,"side safe inset");
            check(VisualizerGeometry.goveeSlotHeight(slot,1)<slot*.9f,"permanent independent gaps");
            check(baseline<h-t&&baseline-.13f*h>=h-VisualizerGeometry.partyBottomInset(w,h),"spectrum separated from cover and bottom edge");
        }
        System.out.println("Party Edge PASS: physical rail/side coverage, opaque palette, real audio floor, safe geometry and continuous rotation");
    }
}
