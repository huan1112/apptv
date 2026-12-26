package vn.vela.tv;
final class SeekPlan {
    private long target=-1;
    boolean pending(){return target>=0;}
    long move(long current,long duration,boolean forward){
        return move(current,duration,forward,10);
    }
    long move(long current,long duration,boolean forward,int seconds){
        long from=pending()?target:current;
        target=Math.max(0,from+(forward?1:-1)*seconds*1000L);
        if(duration>0)target=Math.min(target,Math.max(0,duration-1));
        return target;
    }
    long take(){long t=target;target=-1;return t;}
    static boolean ignoredRange(String range,int status){
        if(status!=200||range==null||!range.startsWith("bytes="))return false;
        int end=range.indexOf('-',6);if(end<7)return false;
        try{return Long.parseLong(range.substring(6,end))>1024*1024;}
        catch(NumberFormatException e){return false;}
    }
}
