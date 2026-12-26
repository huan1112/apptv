package vn.vela.tv;
public class TuningTest {
    public static void main(String[] ignored){
        assert Tuning.bufferMb(192,false)==24;
        assert Tuning.bufferMb(512,false)==28;
        assert Tuning.bufferMb(512,true)==10;
        assert Tuning.bitrate(7000,50000,8000)==7000;
        assert Tuning.bitrate(-1,5000000000L,2000000)==20000000;
        assert Tuning.bitrate(-1,1,0)==-1 && Tuning.bitrate(-1,Long.MAX_VALUE,1)==-1;
        Tuning.Switch s=new Tuning.Switch();
        long original=s.generation;
        assert s.accepts(original);
        for(int i=0;i<10;i++)assert s.next(14,1)==(15+i)%18;
        assert s.target==6 && !s.accepts(original);
        s.reset();assert !s.accepts(original)&&s.accepts(s.generation);
        assert s.next(0,-1)==17 && s.next(0,1)==0;
        s.reset();assert s.target==-1;
        System.out.println("PASS burst, wrap, stale callback, RAM, bitrate");
    }
}
