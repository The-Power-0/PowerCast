package org.fireplay;

import java.util.Arrays;

/** One bounded presentation timeline shared by the PCM worker and display
 * clock. Preserve individual real hop timestamps, even when writes arrive in
 * bursts. The display interpolates between bracketing measured spectra from
 * already-buffered PCM without adding artificial lookahead or changing audio. */
public final class PartySpectrumTimeline {
    private static final int CAPACITY=256, VALUES=VisualizerDynamics.VALUES;
    private static final long MAX_INTERPOLATION_MS=42, HOLD_MS=90, EXPIRE_MS=240;
    private final float[] values=new float[CAPACITY*VALUES];
    private final long[] deadlines=new long[CAPACITY];
    private final float[] last=new float[VALUES];
    private int head,count;
    private long lastDue=-1,lastPushed=-1,lastAudible=-1;

    public synchronized void clear(){
        head=count=0;lastDue=lastPushed=lastAudible=-1;
        Arrays.fill(last,0);
    }
    /** Batch is caller-owned and copied without allocation. */
    public synchronized void pushBatch(float[] batch,long[] times,int n,boolean auto,int offset){
        int limit=Math.min(n,Math.min(batch.length/VALUES,times.length/2));
        for(int i=0;i<limit;i++){
            long accepted=times[2*i],presented=times[2*i+1];
            if(accepted<=0)continue;
            long due=(auto&&presented>0?presented:accepted)+offset;
            if(due<=0)continue;
            // Buffer estimates can shift slightly; never regress in time.
            if(lastPushed>=0)due=Math.max(due,lastPushed+1);
            lastPushed=due;
            if(count==CAPACITY){head=(head+1)%CAPACITY;count--;}
            int tail=(head+count)%CAPACITY;
            System.arraycopy(batch,i*VALUES,values,tail*VALUES,VALUES);
            deadlines[tail]=due;count++;
            if(batch[i*VALUES+24]>.00015f)lastAudible=due;
        }
    }
    /** The worker can wake the display for future buffered audible PCM,
     * while the display itself never publishes it before its deadline. */
    public synchronized boolean audioNear(long now,long hold){
        return lastAudible>=0&&lastAudible>=now-hold;
    }
    /** Returns the newest delivered real deadline, or -1 if inactive. */
    public synchronized long sample(long now,float[] out){
        while(count>0&&deadlines[head]<=now){
            System.arraycopy(values,head*VALUES,last,0,VALUES);
            lastDue=deadlines[head];head=(head+1)%CAPACITY;count--;
        }
        if(lastDue<0||now-lastDue>EXPIRE_MS){
            Arrays.fill(out,0);return -1;
        }
        long gap=count>0?deadlines[head]-lastDue:Long.MAX_VALUE;
        // Only bridge close measurements; do not smear an underrun, gap,
        // or silence into an artificial ramp.
        if(gap>0&&gap<=MAX_INTERPOLATION_MS&&last[24]>.00015f
                &&values[head*VALUES+24]>.00015f){
            float f=Math.max(0,Math.min(1,(now-lastDue)/(float)gap));
            int base=head*VALUES;
            for(int i=0;i<VALUES;i++)out[i]=last[i]+(values[base+i]-last[i])*f;
        }else{
            float scale=now-lastDue<=HOLD_MS?1f:Math.max(0,(EXPIRE_MS-(now-lastDue))/(float)(EXPIRE_MS-HOLD_MS));
            for(int i=0;i<VALUES;i++)out[i]=last[i]*scale;
        }
        return lastDue;
    }
    public synchronized int queued(){return count;}
}
