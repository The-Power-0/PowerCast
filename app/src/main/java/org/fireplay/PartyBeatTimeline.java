package org.fireplay;

/** Bounded queue of actual PCM onset deadlines; unlike FFT frames, they are
 * not overwritten by newer spectrum snapshots. Uses Android uptime clock. */
public final class PartyBeatTimeline {
    private final long[] due = new long[32];
    private int head,count;
    private long last=-1;
    public void clear(){ head=count=0; last=-1; }
    public void push(long accepted,long presented,boolean auto,int offset) {
        if (accepted <= 0) return;
        long at=(auto && presented>0 ? presented : accepted)+offset;
        if (count>0) at=Math.max(at,due[(head+count-1)%due.length]+1);
        if (count==due.length){head=(head+1)%due.length;count--;}
        due[(head+count)%due.length]=at;count++;
    }
    public long poll(long now) {
        while(count>0 && due[head]<=now){
            last=due[head]; head=(head+1)%due.length;count--;
        }
        return last;
    }
    public long next(){return count>0?due[head]:-1;}
}
