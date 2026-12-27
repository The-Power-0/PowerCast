import org.fireplay.PartyColorState;
import org.fireplay.PartyPalette;
import java.util.Arrays;
import org.fireplay.VisualizerGeometry;

public final class PartyVinylTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static float hueDistance(float a, float b) {
        float d = Math.abs(a-b)%360f;
        return Math.min(d,360-d);
    }
    public static void main(String[] args) {
        PartyColorState color=new PartyColorState();
        check(color.angle()==0 && color.beats()==0,"reset");
        color.advance(.016f,.5f,true);
        check(color.angle()>0 && color.beats()==0,"flow is driven by energy without invented beats");
        float initial=color.angle();
        color.beat();
        check(color.beats()==1 && color.angle()>initial+34,"immediate angular movement");
        initial=color.angle();color.advance(.055f,.5f,true);
        check(color.angle()>initial+20,"fast smooth angular impulse");
        initial=color.angle();color.advance(.25f,.5f,false);
        check(color.angle()==initial,"silence stops rotation");
        int[] pixels=new int[1000];
        Arrays.fill(pixels,0,450,0xfff06090);
        Arrays.fill(pixels,450,750,0xff497adc);
        Arrays.fill(pixels,750,950,0xfffa9b30);
        Arrays.fill(pixels,950,1000,0xffffffff);
        float[] hues=PartyPalette.fromPixels(pixels);
        check(hues.length>=3 && hues.length<=4,"meaningful artwork colors");
        for(float wanted:new float[]{340f,220f,32f}){
            boolean found=false;for(float h:hues)if(hueDistance(wanted,h)<15f)found=true;
            check(found,"actual artwork hue retained: "+wanted);
        }
        check(PartyPalette.hueAt(hues,0)==PartyPalette.hueAt(hues,1),"seamless hue cycle");
        for(int angle=0;angle<360;angle+=11){
            float accent=PartyPalette.beatAccent(hues,angle,Float.NaN);
            float top=PartyPalette.hueAt(hues,(270f-angle)/360f);
            float bottom=PartyPalette.hueAt(hues,(90f-angle)/360f);
            check(Math.min(hueDistance(accent,top),hueDistance(accent,bottom))>=44f,"strong contrast for both HDMI edges");
        }
        Arrays.fill(pixels,0xffa90000);
        float[] mono=PartyPalette.fromPixels(pixels);
        check(mono.length==1,"monochrome stays faithful to artwork");
        boolean red=false;for(float h:mono)if(hueDistance(h,0)<1)red=true;
        check(red,"monochrome artwork anchor kept");
        Arrays.fill(pixels,0xffeeeeee);
        check(PartyPalette.fromPixels(pixels)[0]==-1f,"neutral artwork retains neutral lighting");

        for (int[] dim : new int[][]{{1280,720},{1920,1080},{3840,2160},{720,1280},{4,4}}) {
            int w=dim[0], h=dim[1], t=VisualizerGeometry.partyRing(w,h);
            int[] edges=new int[16];
            VisualizerGeometry.partyEdges(w,h,edges);
            // Test every pixel: exactly one strip at edge, exactly zero inside.
            for (int y=0;y<h;y++) for(int x=0;x<w;x++) {
                int hits=0;
                for(int i=0;i<16;i+=4) if(x>=edges[i] && x<edges[i+2] &&
                    y>=edges[i+1] && y<edges[i+3]) hits++;
                boolean border=x<t || x>=w-t || y<t || y>=h-t;
                if(hits!=(border?1:0)) throw new AssertionError("edge-only pixel coverage");
            }
        }
        for(int size : new int[]{180,400,900,1800}) {
            float cx=size*.435f, cy=size*.515f, px=size*.881f, py=size*.142f;
            float radius=size*.39f, length=size*.66f;
            float[] tip=new float[2];
            float previous=radius;
            for(int i=0;i<=100;i++) {
                VisualizerGeometry.vinylStylus(cx,cy,px,py,radius,length,i*.01f,tip);
                double groove=Math.hypot(tip[0]-cx,tip[1]-cy);
                check(Math.abs(groove-radius*(.94-.42*i*.01))<.001*size,"stylus follows groove");
                check(Math.abs(Math.hypot(tip[0]-px,tip[1]-py)-length)<.001*size,"constant arm length");
                check(groove<previous,"stylus travels inward");
                previous=(float)groove;
            }
        }
        System.out.println("Party + Vinyl: PASS (artwork hue clusters, coherent flow, beat contrast, center pixel mask, tonearm geometry)");
    }
}
