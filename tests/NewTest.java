package vn.vela.tv;
import java.util.*;
public class NewTest{
 public static void main(String[] args)throws Exception{
  assert Episodes.index("Show S02E04.mkv")==4 && Episodes.index("Phim Tập 17.mp4")==17;
  assert Episodes.index("4K HDR")==-1;
  assert Episodes.stride(0)==10 && Episodes.stride(8)==30 && Episodes.stride(20)==60;
  assert Episodes.bufferSeconds(30,10,false)==12 && Episodes.bufferSeconds(11,10,false)==30;
  byte[] k=new byte[16],d={1,2,3},v=Bridge.crypt(k,d,true,1);
  assert Arrays.equals(Bridge.crypt(k,v,false,1),d);
  v[14]^=1;
  try{Bridge.crypt(k,v,false,1);throw new AssertionError();}catch(javax.crypto.AEADBadTagException expected){}
  Qr q=new Qr("http://192.168.100.100:12345/#0123456789abcdefghijkl");
  for(boolean[] row:q.dark){for(boolean b:row)System.out.print(b?'1':'0');System.out.println();}
 }
}
