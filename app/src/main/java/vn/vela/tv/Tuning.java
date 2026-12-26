package vn.vela.tv;

/** Decisions without network, Android UI, or persisted channel data. */
final class Tuning {
    static final int SURF_MS=185;
    static final int START_MS=6800, STALL_MS=9000;
    static int bufferMb(int heap,boolean lowRam){
        return lowRam?10:Math.min(28,Math.max(12,heap/8));
    }
    static long bitrate(long known,long length,long duration){
        if(known>0)return known;
        if(length<=0||duration<=0||length>Long.MAX_VALUE/8000)return -1;
        return length*8000/duration;
    }
    static final class Switch {
        int target=-1;
        long generation;
        int next(int current,int delta){
            target=Channels.shift(target<0?current:target,delta);
            return target;
        }
        void reset(){target=-1;generation++;}
        boolean accepts(long stamp){return stamp==generation&&target<0;}
    }
}
