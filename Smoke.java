package vn.vela.tv;
public class Smoke {
 public static void main(String[] args) {
  if(!Core.route("https://example.com/a.mkv").equals("Vhttps://example.com/a.mkv")
     || !Core.route("tìm phim").contains("%C3%AC")
     || Core.buffer(96)!=12 || !Core.blocked("x.doubleclick.net")
     || Core.blocked("news.example.com")) throw new AssertionError();
  System.out.println("JNI OK");
 }
}
