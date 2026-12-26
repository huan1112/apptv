package vn.vela.tv;
import vn.vela.tv.Recovery.Step;
class RecoveryTest{
 static void is(Step got,Step want){if(got!=want)throw new AssertionError(got+" != "+want);}
 public static void main(String[] args){
  Recovery r=new Recovery();
  // A working source that stalls is tried again before moving on.
  is(r.failed(true,3),Step.AGAIN);
  // Once it plays steadily again the slate is clean, however often this happens.
  for(int i=0;i<20;i++){r.stable();is(r.failed(true,1),Step.AGAIN);}
  if(!r.proven)throw new AssertionError("proven");
  // Sources that never show a picture are each tried once, then it gives up.
  r.reset();
  is(r.failed(false,3),Step.NEXT);is(r.failed(false,3),Step.NEXT);is(r.failed(false,3),Step.GIVE_UP);
  // Flickering briefly never loops for ever.
  r.reset();int n=0;
  while(r.failed(true,2)!=Step.GIVE_UP)if(++n>10)throw new AssertionError("loop");
  System.out.println("PASS source recovery");
 }
}
