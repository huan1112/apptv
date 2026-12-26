package vn.vela.tv;
class SteerTest{
 static void ok(boolean v){if(!v)throw new AssertionError();}
 public static void main(String[] args){
  Steer s=new Steer();
  float[] p=s.move(10,0,1000,600);
  ok(s.x==510&&s.y==300&&p[0]==0&&p[1]==0);
  p=s.move(0,-400,1000,600);ok(s.y==0&&p[1]==-100);
  p=s.move(0,900,1000,600);ok(s.y==599&&p[1]==301);
  p=s.move(5000,0,1000,600);ok(s.x==999&&p[0]>0);
  s.place(500,300);ok(s.x==499&&s.y==299);
  ok(Steer.step(0,16)==16&&Steer.step(3,16)>16&&Steer.step(100,16)==64);
  System.out.println("PASS cursor movement");
 }
}
