package vn.vela.tv;
class ErrorLogTest{
 static void ok(boolean v){if(!v)throw new AssertionError();}
 public static void main(String[] args){
  ok(ErrorLog.scrub("Lỗi https://user@cdn.example.com:8443/a/b.m3u8?token=abc (403)").equals("Lỗi cdn.example.com (403)"));
  ok(ErrorLog.scrub("smb://192.168.1.2/share/phim.mkv").equals("192.168.1.2"));
  ok(ErrorLog.scrub(null).isEmpty());
  String log=ErrorLog.add("[]",1,"1.0","Phim","hỏng");
  log=ErrorLog.add(log,2,"1.0","Phim","hỏng");
  ok(ErrorLog.rows(log).size()==1&&ErrorLog.rows(log).get(0).optLong(0)==2);
  for(int i=0;i<30;i++)log=ErrorLog.add(log,10+i,"1.0","Phim","lỗi "+i);
  ok(ErrorLog.rows(log).size()==ErrorLog.LIMIT&&ErrorLog.rows(log).get(0).optString(3).equals("lỗi 29"));
  ok(ErrorLog.rows("not json").isEmpty());
  ok(ErrorLog.trace(new RuntimeException("outer",new IllegalStateException("inner"))).startsWith("java.lang.IllegalStateException: inner"));
  System.out.println("PASS error log");
 }
}
