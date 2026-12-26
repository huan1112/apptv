package vn.vela.tv;
class SeekTest {
    static void verify(boolean ok){ if(!ok)throw new AssertionError(); }
    public static void main(String[] args){
        SeekPlan p=new SeekPlan();
        verify(!p.pending());
        for(int i=0;i<5;i++)p.move(631000,1247541,true);
        verify(p.take()==681000 && p.take()==-1);
        p.move(631000,1247541,true);p.move(631000,1247541,false);
        verify(p.take()==631000);
        verify(p.move(2400,1247541,false)==0);p.take();
        verify(p.move(1247000,1247541,true)==1247540);p.take();
        verify(p.move(4500,-1,true)==14500);p.take();
        verify(SeekPlan.ignoredRange("bytes=2998714964-",200));
        verify(!SeekPlan.ignoredRange("bytes=2998714964-",206));
        verify(!SeekPlan.ignoredRange("bytes=0-",200));
        verify(!SeekPlan.ignoredRange("bytes=1-22",200));
        verify(!SeekPlan.ignoredRange(null,200));
        System.out.println("PASS: burst, reversal, bounds, unknown duration, HTTP 200 and 206, >2 GiB");
    }
}
