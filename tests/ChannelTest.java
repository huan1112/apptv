package vn.vela.tv;
import java.net.URI;
import java.util.*;
public class ChannelTest {
 public static void main(String[] args) {
  int n=Channels.names.length;
  assert n==18 && Channels.slugs.length==n;
  Set<String> ids=new HashSet<>(),sites=new HashSet<>();
  for(int i=0;i<n;i++){
   String stream=Channels.stream(i),site=Channels.url(i);
   assert stream.startsWith("https://")&&stream.endsWith(".m3u8")&&URI.create(stream).getHost()!=null&&ids.add(stream);
   assert site.startsWith("https://")&&URI.create(site).getHost()!=null&&sites.add(site);
   assert Channels.shift(Channels.shift(i,1),-1)==i;
  }
  assert Channels.shift(0,-1)==n-1 && Channels.shift(n-1,1)==0;
  assert Channels.url(10).endsWith("/htv7-hd/")&&Channels.url(11).endsWith("/htv9-hd/");
  assert Channels.stream(15).contains("/vtv5tnb/")&&Channels.stream(16).contains("/vtv5tn/");
  System.out.println("18 unique streams and fallback URLs. Navigation PASS.");
 }
}
