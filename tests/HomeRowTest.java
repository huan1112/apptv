package vn.vela.tv;
import java.util.*;
class HomeRowTest{
 public static void main(String[] args){
  List<History.Entry> all=new ArrayList<>();
  all.add(new History.Entry("finished","A",0,1000,9));
  all.add(new History.Entry("unknown length","B",500,0,8));
  for(int i=0;i<9;i++)all.add(new History.Entry("film"+i,"C",500,1000,7-i));
  List<History.Entry> out=HomeRow.pick(all);
  if(out.size()!=HomeRow.MAX||!out.get(0).link.equals("film0"))throw new AssertionError();
  System.out.println("PASS home row choice");
 }
}
