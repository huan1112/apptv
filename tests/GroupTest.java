package vn.vela.tv;
class GroupTest{
 static void same(String a,String b){if(!TvBook.canon(a).equals(TvBook.canon(b)))throw new AssertionError(a+" / "+b+" "+TvBook.canon(a));}
 static void in(String name,String group){if(!java.util.Objects.equals(TvBook.family(name),group))throw new AssertionError(name+" "+TvBook.family(name));}
 public static void main(String[] x){
  same("VTV1 HD (720p)","vtv1");same("VTV5 Tay Nam Bo HD","vtv5-tay-nam-bo");same("VTV5 Tây Nguyên","vtv5-tay-nguyen");same("VTV10","vtvct");
  same("Vinh Long TV 2","thvl2");same("HTV Thể Thao","htvthethao");same("HTV Sports (1080p)","htvthethao");same("HTV7HD [Geo-blocked]","htv7");
  same("Đồng Tháp TV1","Dong Thap TV1");
  if(TvBook.canon("VTV1").equals(TvBook.canon("VTV10"))||TvBook.canon("NHK").equals(TvBook.canon("NHK World")))throw new AssertionError();
  if(TvBook.canon("日本テレビ").isEmpty())throw new AssertionError();
  for(String s:Channels.slugs)in(s,s.startsWith("vtv")?"VTV":s.startsWith("htv")?"HTV":"Vĩnh Long");
  in("HTVC Phim","HTV");in("SCTV9","SCTV");in("VTC14 HD","VTC");in("ANTV","Quốc gia và Hà Nội");in("HanoiTV1","Quốc gia và Hà Nội");in("An Giang TV 1",null);in("Hà Giang TV",null);
  java.text.SimpleDateFormat z=new java.text.SimpleDateFormat("yyyyMMddHHmmss Z",java.util.Locale.US);
        long seven=TvBook.when(z,"20261225190000 +0700");
        if(seven<=0||TvBook.when(z,TvBook.local("VTV1.HD.vn","20261225190000 -0600"))!=seven)throw new AssertionError("offset");
        if(TvBook.when(z,TvBook.local("VTV1.HD.vn","20261225120000 +0000"))!=seven)throw new AssertionError("utc");
        if(TvBook.when(z,TvBook.local("CNN.us","20261225060000 -0600"))!=seven)throw new AssertionError("foreign");
        System.out.println("PASS nguồn cùng kênh, nhóm đài");
 }
}
