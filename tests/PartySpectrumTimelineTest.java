import org.fireplay.*;
import java.util.Arrays;
public final class PartySpectrumTimelineTest {
    static void check(boolean v,String message){if(!v)throw new AssertionError(message);}
    static float[] batch(float... levels){
        float[] out=new float[levels.length*26];
        for(int i=0;i<levels.length;i++){Arrays.fill(out,i*26,i*26+24,levels[i]);out[i*26+24]=.2f;}
        return out;
    }
    public static void main(String[] args){
        PartySpectrumTimeline timeline=new PartySpectrumTimeline();
        float[] values=batch(.1f,.5f,.9f), out=new float[26];
        timeline.pushBatch(values,new long[]{1000,1700,1012,1712,1023,1723},3,true,0);
        check(timeline.audioNear(1000,450),"buffered PCM wakes renderer");
        check(timeline.sample(1699,out)==-1&&out[0]==0,"no onset before first presentation");
        check(timeline.sample(1700,out)==1700&&Math.abs(out[0]-.1f)<.001,"first deadline exact");
        check(timeline.sample(1706,out)==1700&&Math.abs(out[0]-.3f)<.001,"real interpolated spectrum");
        check(timeline.sample(1717,out)==1712&&out[0]>.65f&&out[0]<.7f,"next hop contributes rather than being discarded");
        check(timeline.sample(1723,out)==1723&&Math.abs(out[0]-.9f)<.001,"latest sample exact");
        check(timeline.sample(1970,out)==-1&&out[0]==0,"stale data expires");
        timeline.clear();
        check(!timeline.audioNear(2000,450),"epoch clears future signal");
        timeline.pushBatch(batch(.3f,.8f),new long[]{1000,3400,1100,3500},2,false,100);
        timeline.sample(1150,out);check(Math.abs(out[0]-.3)<.01,"manual trim and no smear across gaps");
        timeline.clear();
        // 60 Hz display advances continuously through 86 Hz audio snapshots
        // delivered in 4-hop bursts 700 ms ahead of hardware playout.
        for(int i=0;i<200;i+=4){
            float[] b=new float[4*26];long[] t=new long[8];
            for(int j=0;j<4;j++){float f=(i+j)/200f;b[j*26]=f;b[j*26+24]=.1f;t[j*2]=10000+Math.round((i+j)*512000f/44100);t[j*2+1]=t[j*2]+700;}
            timeline.pushBatch(b,t,4,true,0);
        }
        float last=-1;
        for(int i=0;i<130;i++){
            long now=10700+Math.round(i*1000f/60);
            check(timeline.sample(now,out)>=0,"continuous timestamped sample");
            check(out[0]>last,"every 60 Hz display frame gets a new real interpolated value");
            last=out[0];
        }
        System.out.println("Party presentation timeline PASS (burst retention, 60 Hz interpolation, trim, gaps, reset, silence)");
    }
}
