package vn.vela.tv;
public class NativeTest {
 public static void main(String[] args){
 int total=0,multi=0;
 for(int i=0;i<Channels.slugs.length;i++){
 String[] links=Core.sources(Channels.slugs[i],0).split("\n");
 assert links[0].equals(Channels.stream(i)):Channels.slugs[i];
 total+=links.length;
 if(links.length>1){multi++;assert Core.sources(Channels.slugs[i],1).startsWith(links[1]);}}
 assert total==33&&multi==13;
 assert Core.window(50,20,false)==12;
 assert Core.playlist("#EXTM3U\n#EXTINF:-1,Kênh\n../x.m3u8","https://a.vn/a/test").equals("Kênh\tKênh\thttps://a.vn/x.m3u8");
 System.out.println(total+" links, "+multi+" with backups");
 }}
