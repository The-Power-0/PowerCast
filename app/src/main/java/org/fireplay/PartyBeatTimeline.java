package org.fireplay;

/** Bounded queue of sample-clock onset deadlines. Packed events avoid UI allocations. */
public final class PartyBeatTimeline {
    public static final int KICK=1,SNARE=2,HAT=4,ACCENT=8;
    private final long[] due = new long[64];
    private int head,count;
    private long last=-1;
    public static long pack(long at,int kind,int strength){
        return at<=0?-1:(at<<14)|((long)Math.max(0,Math.min(1000,strength))<<4)|(kind&15);
    }
    public static long time(long event){return event<0?-1:event>>>14;}
    public static int kind(long event){return event<0?0:(int)(event&15);}
    public static float strength(long event){return event<0?0f:((event>>>4)&1023)/1000f;}
    public void clear(){ head=count=0; last=-1; }
    public void push(long accepted,long presented,boolean auto,int offset){
        push(accepted,presented,auto,offset,ACCENT,1000);
    }
    public void push(long accepted,long presented,boolean auto,int offset,int kind,int strength){
        if(accepted<=0)return;
        long at=(auto&&presented>0?presented:accepted)+offset;
        if(count>0)at=Math.max(at,time(due[(head+count-1)%due.length])+1);
        if(count==due.length){head=(head+1)%due.length;count--;}
        due[(head+count)%due.length]=pack(at,kind,strength);count++;
    }
    public long pollEvent(long now){
        while(count>0&&time(due[head])<=now){
            last=due[head];head=(head+1)%due.length;count--;
        }
        return last;
    }
    public long nextEvent(){return count>0?due[head]:-1;}
    public long poll(long now){return time(pollEvent(now));}
    public long next(){return time(nextEvent());}
}
