package vn.vela.tv;
import java.util.*;
class HistoryTest{
 public static void main(String[] args){
    List<History.Entry> list=History.decode("[]");
    for(int i=0;i<45;i++)History.update(list,new History.Entry("url"+i,"Tập "+i,623000,1247000));
    if(list.size()!=40|| !list.get(0).link.equals("url44"))throw new AssertionError();
    History.update(list,new History.Entry("url12","Mục Thần Ký • Tập 62",623000,1247000));
    List<History.Entry> out=History.decode(History.encode(list));
    if(!out.get(0).title.equals("Mục Thần Ký • Tập 62")||out.size()!=40||out.get(0).pos!=623000)throw new AssertionError();
    if(!out.get(0).toString().contains("10:23"))throw new AssertionError();
    if(!History.decode("bad input").isEmpty())throw new AssertionError();
    System.out.println("PASS: "+out.get(0)+"; cap, recency, dedup, restore, malformed data");
 }
}
