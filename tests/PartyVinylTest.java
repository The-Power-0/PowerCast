import org.fireplay.PartyColorState;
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
        PartyColorState color = new PartyColorState(347);
        float initial=color.hue();
        color.beat();
        float first=color.hue();
        check(hueDistance(first,initial)>60,"large immediate hue change");
        for(int i=0;i<20;i++) check(color.hue()==first,"no timer hue changes");
        color.beat();
        check(hueDistance(first,color.hue())>60,"second onset changes hue");
        color.reset(25);
        check(color.hue()==42,"curated artwork-adjacent palette");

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
        System.out.println("Party + Vinyl: PASS (immediate coherent hue steps, hold, center pixel mask, tonearm geometry)");
    }
}
