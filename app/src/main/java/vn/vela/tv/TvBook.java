package vn.vela.tv;
import android.app.*;
import android.content.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.text.*;
import org.xmlpull.v1.XmlPullParser;
import okhttp3.*;

final class TvBook {
    final LiveTV a;
    final SharedPreferences p;
    /** Built in: {name, slug}. Imported: {name, id, url}. Free: {name, id, "url url…", group}. */
    final ArrayList<String[]> channels=new ArrayList<>();
    /** key, title, public lists to read, names to keep ("" keeps all), "home" keeps channels limited to Vietnam. */
    static final String[][] FREE={
        {"vn","Đài tỉnh","vn","","home"},
        {"news","Tin tức quốc tế","fr de jp kr sg uk us qa tr cn tw","france 24 english|france 24 french|dw english|nhk world|arirang tv korea|arirang tv world|cna|al jazeera english|euronews english|euronews french|sky news|abc news live|bloomberg tv europe|bloomberg tv +|bloomberg originals|cgtn|trt world|africanews english|nbc news now|gb news|livenow|taiwanplus",""},
        {"kr","Hàn Quốc","kr","",""},{"jp","Nhật Bản","jp","",""},{"cn","Trung Quốc","cn","",""},{"tw","Đài Loan","tw","",""},
        {"th","Thái Lan","th","",""},{"sg","Singapore","sg","",""},{"fr","Pháp","fr","",""},{"de","Đức","de","",""},
        {"uk","Anh","uk","",""},{"us","Mỹ","us","",""},{"au","Úc","au","",""}};
    private static final String LISTS="https://raw.githubusercontent.com/iptv-org/iptv/master/streams/";
    private static final long REFRESH=3*86400000L,RETRY=1800000L;
    private static volatile boolean loadingFree;
    final SharedPreferences store;
    /** Schedules are large. Kept apart so that saving a channel does not rewrite them. */
    final SharedPreferences guide;
    Call job;
    TvBook(LiveTV a){
        this.a=a;p=a.getSharedPreferences("lineup",0);store=a.getSharedPreferences("free",0);guide=a.getSharedPreferences("epg",0);
        if(p.contains("epg")){guide.edit().putString("epg",p.getString("epg","")).apply();p.edit().remove("epg").apply();}
        // Up to 1.4 the suggested guide held Indian stations only.
        if(guide.getInt("form",0)!=2)guide.edit().clear().putInt("form",2).apply();
        for(int i=0;i<Channels.names.length;i++)channels.add(new String[]{Channels.names[i],Channels.slugs[i]});
        for(int i=0;i<channels.size();i++)names.put(canon(Channels.slugs[i]),i);
        for(String line:p.getString("custom","").split("\n")){
            String[] f=line.split("\t",3);
            if(f.length==3&&f[2].startsWith("https://"))join(f,true);
        }
        Set<String> on=freeSet();
        for(String[] g:FREE)if(on.contains(g[0]))for(String line:store.getString("list."+g[0],"").split("\n")){
            String[] f=line.split("\t",4);
            if(f.length==4&&f[2].startsWith("https://"))join(f,g[0].equals("vn"));
        }
    }
    /** Extra addresses for a channel already in the list, and the row each Vietnamese or imported name belongs to. */
    private final Map<Integer,LinkedHashSet<String>> extra=new HashMap<>();
    private final Map<String,Integer> names=new HashMap<>();
    private final Map<Integer,String[]> cache=new HashMap<>();
    /** One channel, many sources: the same name joins the row that is already there. */
    private void join(String[] f,boolean byName){
        String name=byName?canon(f[0]):"";Integer at=name.isEmpty()?null:names.get(name);
        if(at==null){if(!name.isEmpty())names.put(name,channels.size());channels.add(f);return;}
        extra.computeIfAbsent(at,k->new LinkedHashSet<>()).addAll(Arrays.asList(f[2].split(" ")));
    }
    /** "VTV1 HD (720p)", "vtv-1" and "VTV1" are one channel. Regional VTV names follow the built-in ones. */
    private static java.util.regex.Pattern re(String s){return java.util.regex.Pattern.compile(s);}
    private static final java.util.regex.Pattern MARKS=re("\\p{M}+"),NOTE=re("\\([^)]*\\)|\\[[^\\]]*\\]"),QUALITY=re("\\b(full ?hd|fhd|uhd|hd|sd|4k|hevc|h\\.?265|\\d{3,4}p)\\b"),
        JUNK=re("[^\\p{L}\\p{N}+]"),TAIL=re("^((?:vtv|htv|thvl|sctv|vtc)\\d+)hd$"),VINHLONG=re("^(?:vinhlongtv|thvinhlong|vinhlong)(\\d)$");
    static String canon(String name){
        String s=java.text.Normalizer.normalize(name.toLowerCase(Locale.ROOT).replace('đ','d'),java.text.Normalizer.Form.NFD);
        s=MARKS.matcher(s).replaceAll("");s=JUNK.matcher(QUALITY.matcher(NOTE.matcher(s).replaceAll(" ")).replaceAll(" ")).replaceAll("");
        s=VINHLONG.matcher(TAIL.matcher(s).replaceFirst("$1")).replaceFirst("thvl$1");
        switch(s){
            case "vtv10":case "vtvcantho":case "vtv10cantho":return "vtvct";
            case "vtv5tnb":return "vtv5taynambo";
            case "vtv5tn":return "vtv5taynguyen";
            case "htvsports":case "htvsport":case "htvtt":return "htvthethao";
            default:return s;
        }
    }
    /** Broadcaster a Vietnamese channel belongs to, or null. */
    static String family(String name){
        String s=canon(name);
        if(s.startsWith("vtvcab"))return "VTVcab";
        if(s.matches("vtv(\\d.*|ct)"))return "VTV";
        if(s.matches("htvc?(\\d.*|thethao|c.*)"))return "HTV";
        if(s.matches("thvl\\d*"))return "Vĩnh Long";
        if(s.matches("sctv\\d.*"))return "SCTV";
        if(s.matches("vtc\\d.*"))return "VTC";
        if(s.matches("(antv|anninhtv|qpvn|quocphong.*|quochoi.*|nhandan.*|vnews|ttxvn|vietnamtoday|tvbvietnam|vov.*|hanoi.*)"))return "Quốc gia và Hà Nội";
        return null;
    }
    Set<String> freeSet(){return p.getStringSet("freeSet",new HashSet<>(Arrays.asList("vn","news")));}
    /** Tab a channel belongs to. */
    private final Map<Integer,String> groups=new HashMap<>();
    String group(int i){return groups.computeIfAbsent(i,this::place);}
    private String place(int i){
        String[] c=channels.get(i);boolean home=c.length!=4||c[3].equals(FREE[0][1]);
        String f=home?family(c.length==2?c[1]:c[0]):null;
        return f!=null?f:c.length==4?c[3]:"Danh sách của tôi";
    }
    int find(String key,int fallback){if(key!=null)for(int i=0;i<size();i++)if(key(i).equals(key))return i;return shift(fallback,0);}
    boolean bad(int i){return System.currentTimeMillis()-store.getLong("bad."+key(i),0)<86400000L;}
    void mark(int i,boolean bad){
        String k="bad."+key(i);if(bad)store.edit().putLong(k,System.currentTimeMillis()).apply();else if(store.contains(k))store.edit().remove(k).apply();
    }
    /** Read the public lists again when they are older than three days. Runs quietly; `done` is called on the UI thread. */
    void refreshFree(boolean force,Runnable done){
        long now=System.currentTimeMillis();ArrayList<String[]> due=new ArrayList<>();Set<String> on=freeSet();
        for(String[] g:FREE)if(on.contains(g[0])&&(force||now-store.getLong("at."+g[0],0)>REFRESH&&now-store.getLong("try."+g[0],0)>RETRY))due.add(g);
        if(due.isEmpty()||loadingFree)return;
        loadingFree=true;
        new Thread(()->{
            int saved=0;
            try{
                for(String[] g:due){
                    SharedPreferences.Editor e=store.edit().putLong("try."+g[0],System.currentTimeMillis());
                    StringBuilder raw=new StringBuilder();boolean whole=true;
                    for(String code:g[2].split(" ")){
                        Call c=Guest.HTTP.newCall(new Request.Builder().url(LISTS+code+".m3u").build());
                        c.timeout().timeout(20,java.util.concurrent.TimeUnit.SECONDS);
                        try(Response r=c.execute()){if(r.isSuccessful())raw.append(Guest.text(r,2097152)).append('\n');else whole=false;}
                        catch(IOException x){whole=false;}
                    }
                    String rows=Core.free(raw.toString(),g[1],g[3],!g[4].isEmpty());
                    // A partial download never replaces a list that already works.
                    if(rows!=null&&!rows.isEmpty()&&(whole||store.getString("list."+g[0],"").isEmpty())){
                        e.putString("list."+g[0],rows);if(whole)e.putLong("at."+g[0],System.currentTimeMillis());saved++;
                    }
                    e.apply();
                }
            }finally{loadingFree=false;}
            boolean ok=saved>0;
            a.runOnUiThread(()->{if(a.isDestroyed())return;if(ok)done.run();else if(force)Quick.say(a,"Chưa tải được danh sách đài. Kiểm tra mạng rồi thử lại.");});
        },"TV-Free").start();
    }
    void freeMenu(){
        String[] names=new String[FREE.length];boolean[] on=new boolean[FREE.length];Set<String> set=new HashSet<>(freeSet());
        for(int i=0;i<FREE.length;i++){names[i]=FREE[i][1];on[i]=set.contains(FREE[i][0]);}
        new AlertDialog.Builder(a).setTitle("Đài miễn phí")
            .setMultiChoiceItems(names,on,(d,i,yes)->{if(yes)set.add(FREE[i][0]);else set.remove(FREE[i][0]);})
            .setPositiveButton("Lưu và cập nhật",(d,i)->{
                p.edit().putStringSet("freeSet",new HashSet<>(set)).apply();a.reload();
                if(!set.isEmpty()){Quick.say(a,"Đang tải danh sách đài…");refreshFree(true,a::freshen);}
            }).setNegativeButton("Hủy",null).show();
    }
    int size(){return channels.size();}
    int shift(int i,int delta){return Math.floorMod(i+delta,size());}
    String label(int i){return (i+1)+"  "+channels.get(i)[0];}
    String key(int i){String[] c=channels.get(i);return c.length==2?c[1]:c.length==4?"free."+c[1]:"custom."+c[0]+c[1];}
    boolean star(int i){return p.getBoolean("star."+key(i),false);}
    void toggle(int i){p.edit().putBoolean("star."+key(i),!star(i)).apply();Quick.say(a,star(i)?"Đã thêm yêu thích":"Đã bỏ yêu thích");}
    /** Every source of a channel, starting from the one that worked last time. */
    String[] links(int i,int first){
        String[] all=cache.computeIfAbsent(i,this::gather),out=new String[all.length];
        for(int k=0;k<all.length;k++)out[k]=all[Math.floorMod(k+first,all.length)];
        return out;
    }
    int count(int i){return cache.computeIfAbsent(i,this::gather).length;}
    private String[] gather(int i){
        String[] c=channels.get(i);LinkedHashSet<String> raw=new LinkedHashSet<>(),out=new LinkedHashSet<>();
        raw.addAll(Arrays.asList(c.length==2?Core.sources(c[1],0).split("\n"):c[2].split(" ")));
        LinkedHashSet<String> more=extra.get(i);if(more!=null)raw.addAll(more);
        // Many lists hide HLS behind an address without .m3u8.
        for(String u:raw)out.add(PLAIN.matcher(u).matches()?u:u.replaceFirst("#.*$","")+"#hls");
        // A lone imported address may also be a plain file.
        if(c.length==3&&raw.size()==1)out.addAll(raw);
        return out.toArray(new String[0]);
    }
    void cancel(){if(job!=null)job.cancel();job=null;}
    private static final java.util.regex.Pattern PLAIN=java.util.regex.Pattern.compile("(?i).*\\.(m3u8|mpd|mp4|ts|mkv)([?#].*)?");
    boolean origin(){return p.getBoolean("origin",false);}
    void ask(boolean guide,String text){
        EditText url=new EditText(a);url.setSingleLine();url.setHint("https://…");url.setText(text);
        new AlertDialog.Builder(a).setTitle(guide?"XMLTV hoặc XMLTV.GZ":"Nhập kênh từ HTTPS").setView(url)
         .setMessage(guide?"Tải một lần. Mã kênh trong lịch phải khớp danh sách. Bấm INFO khi xem để đọc lịch.":"Tối đa 400 kênh HTTPS, tự mở các danh sách .m3u lồng bên trong. Chỉ dùng nguồn tin cậy. Danh sách mới thay danh sách riêng cũ.")
         .setPositiveButton("Nạp",(x,y)->load(url.getText().toString().trim(),guide)).setNegativeButton("Hủy",null).show();
    }
    /** Follow playlists that only point to other playlists, up to six of them. */
    private String expand(String rows)throws IOException{
        LinkedHashSet<String> all=new LinkedHashSet<>();int opened=0;
        for(String row:rows.split("\n")){
            String[] f=row.split("\t",3);
            if(f.length==3&&f[2].matches("(?i)[^?#]*\\.m3u([?#].*)?")&&opened<6){
                opened++;Call c=Guest.HTTP.newCall(new Request.Builder().url(f[2]).build());c.timeout().timeout(15,java.util.concurrent.TimeUnit.SECONDS);
                try(Response r=c.execute()){
                    if(r.isSuccessful())for(String s:Core.playlist(Guest.text(r,1048576),r.request().url().toString()).split("\n"))if(!s.isEmpty())all.add(s);
                }catch(IOException ignored){}
            }else if(!row.isEmpty())all.add(row);
        }
        StringBuilder out=new StringBuilder();int n=0;
        for(String s:all){if(n++>=400)break;if(out.length()>0)out.append('\n');out.append(s);}
        return out.toString();
    }
    void menu(){
        new AlertDialog.Builder(a).setTitle("IPTV và lịch phát sóng").setItems(new String[]{"Đài miễn phí  ·  chọn nhóm","Nhập danh sách M3U / M3U8","Lịch phát sóng","Xóa kênh riêng","Xóa lịch",origin()?"Ưu tiên link gốc của đài  ·  Bật":"Ưu tiên link gốc của đài  ·  Tắt"},(d,i)->{
            if(i==0){freeMenu();return;}
            if(i==5){p.edit().putBoolean("origin",!origin()).apply();Quick.say(a,origin()?"Lấy link từ trang của đài trước, mở kênh chậm hơn vài giây":"Dùng nguồn có sẵn trước, lấy link gốc khi nguồn lỗi");return;}
            if(i>=3){
                new AlertDialog.Builder(a).setMessage(i==3?"Xóa danh sách đã nhập?":"Xóa lịch đã lưu?").setNegativeButton("Hủy",null).setPositiveButton("Xóa",(x,y)->{cancel();(i==3?p:guide).edit().remove(i==3?"custom":"epg").apply();a.reload();}).show();return;
            }
            if(i==2)new AlertDialog.Builder(a).setTitle("Lịch phát sóng").setItems(new String[]{"Cập nhật lịch Việt Nam ngay","Dùng địa chỉ XMLTV khác"},(x,y)->{if(y==1)ask(true,p.getString("epgUrl",""));else{p.edit().remove("epgUrl").apply();Quick.say(a,"Đang nạp lịch…");refreshGuide(true,a::guideReady);}}).show();
            else ask(false,"");
        }).show();
    }
    /** Public guide for Vietnamese stations. */
    static final String[] GUIDES={"https://epg.lat/files/vn.xml.gz"};
    private static volatile boolean loadingGuide;
    /** Reads the schedule twice a day without disturbing what is on screen. */
    void refreshGuide(boolean force,Runnable done){
        long now=System.currentTimeMillis();
        if(loadingGuide||!force&&(now-guide.getLong("at",0)<10*3600000L||now-guide.getLong("try",0)<RETRY))return;
        loadingGuide=true;String own=p.getString("epgUrl","");
        new Thread(()->{
            String result="";
            try{
                for(String url:own.isEmpty()?GUIDES:new String[]{own}){
                    Call c=Guest.HTTP.newCall(new Request.Builder().url(url).build());c.timeout().timeout(90,java.util.concurrent.TimeUnit.SECONDS);
                    try(Response r=c.execute()){
                        if(!r.isSuccessful())continue;
                        try(InputStream in=unzip(r.body().byteStream(),67108864)){result=parse(in);}
                    }catch(Exception ignored){}
                    if(!result.isEmpty())break;
                }
            }finally{loadingGuide=false;}
            SharedPreferences.Editor e=guide.edit().putLong("try",System.currentTimeMillis());
            if(!result.isEmpty())e.putString("epg",result).putLong("at",System.currentTimeMillis());
            e.apply();boolean ok=!result.isEmpty();
            a.runOnUiThread(()->{if(a.isDestroyed())return;if(ok){epg=null;done.run();if(force)Quick.say(a,"Đã nạp lịch phát sóng");}else if(force)Quick.say(a,"Chưa đọc được lịch. Thử lại sau hoặc dùng địa chỉ khác.");});
        },"TV-Guide").start();
    }
    private static InputStream unzip(InputStream raw,int max)throws IOException{
        BufferedInputStream s=new BufferedInputStream(raw,65536);s.mark(2);boolean gz=s.read()==31&&s.read()==139;s.reset();
        return new Bounded(gz?new java.util.zip.GZIPInputStream(s,65536):s,max);
    }
    String logo(int i){String[] c=channels.get(i);return Art.logo(a,c[1],c.length==2?c[1]:c[0]);}
    void load(String url,boolean guide){
        cancel();Call c;
        try{
            if(!url.startsWith("https://"))throw new IllegalArgumentException();
            c=Guest.HTTP.newCall(new Request.Builder().url(url).build());
        }catch(Exception e){Quick.say(a,"Cần liên kết HTTPS");return;}
        job=c;Quick.say(a,"Đang nạp…");
        new Thread(()->{
            try(Response r=c.execute()){
                if(!r.isSuccessful()||r.body()==null)throw new IOException();
                try(InputStream in=unzip(r.body().byteStream(),guide?67108864:1048576)){
                    String result;int skipped=0;
                    if(guide)result=parse(in);
                    else{
                        ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] chunk=new byte[8192];int n;
                        while((n=in.read(chunk))!=-1)b.write(chunk,0,n);
                        String raw=b.toString("UTF-8");
                        result=expand(Core.playlist(raw,r.request().url().toString()));
                        int plain=0;for(String l:raw.split("\n"))if(l.trim().startsWith("http://"))plain++;
                        skipped=plain;
                    }
                    if(result==null||result.isEmpty())throw new IOException();
                    String note=guide?"Đã nạp lịch":"Đã nạp "+result.split("\n").length+" kênh"+(skipped>0?". Bỏ "+skipped+" kênh HTTP không mã hóa":"");
                    a.runOnUiThread(()->{if(job!=c||a.isDestroyed())return;job=null;
                        (guide?this.guide:p).edit().putString(guide?"epg":"custom",result).apply();if(guide)p.edit().putString("epgUrl",url).apply();a.reload();Quick.say(a,note);});
                }
            }catch(Exception e){a.runOnUiThread(()->{if(job==c){job=null;Quick.say(a,guide?"Không đọc được lịch hoặc mã kênh không khớp":"Không đọc được danh sách HTTPS");}});}
        },"TV-Import").start();
    }
    static final class Bounded extends FilterInputStream{
        int left;Bounded(InputStream in,int max){super(in);left=max;}
        public int read()throws IOException{if(--left<0)throw new IOException();return super.read();}
        public int read(byte[] b,int off,int len)throws IOException{if(left<=0)throw new IOException();int n=super.read(b,off,Math.min(len,left));if(n>0)left-=n;return n;}
    }
    static String norm(String key){return key.toLowerCase(Locale.ROOT).replaceFirst("(\\.vn(@.*)?|[-_ ]?hd)$","").replaceAll("[^a-z0-9]","");}
    /** Some guides stamp Vietnamese clock times with an American offset. No station here is west of Greenwich. */
    static String local(String station,String text){
        return text!=null&&text.length()>15&&station.endsWith(".vn")&&text.indexOf('-',14)>0?text.substring(0,14)+" +0700":text;
    }
    static long when(SimpleDateFormat fmt,String text){
        try{return fmt.parse(text.length()==14?text+" +0700":text).getTime();}catch(Exception e){return 0;}
    }
    String parse(InputStream in)throws Exception{
        XmlPullParser x=android.util.Xml.newPullParser();x.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);x.setInput(in,"UTF-8");
        SimpleDateFormat fmt=new SimpleDateFormat("yyyyMMddHHmmss Z",Locale.US);
        // Guides name stations in their own way, so an id or any display name may match.
        Map<String,String> want=new HashMap<>(),ids=new HashMap<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<size();i++){String[] c=channels.get(i);want.putIfAbsent(norm(c[1]),key(i));want.putIfAbsent(canon(c.length==2?c[1]:c[0]),key(i));}
        want.remove("");String station=null;
        String key=null;long begin=0,end=0,now=System.currentTimeMillis();StringBuilder out=new StringBuilder();
        for(int ev=x.getEventType();ev!=XmlPullParser.END_DOCUMENT;ev=x.nextToken()){
            if(ev==XmlPullParser.DOCDECL)throw new IOException();
            if(ev==XmlPullParser.END_TAG&&"programme".equals(x.getName()))key=null;
            if(ev!=XmlPullParser.START_TAG)continue;
            if("channel".equals(x.getName())){
                station=x.getAttributeValue(null,"id");
                if(station!=null){String k=want.get(norm(station));if(k==null)k=want.get(canon(station));if(k!=null)ids.put(station,k);}
            }else if("display-name".equals(x.getName())){
                String k=want.get(canon(x.nextText()));if(k!=null&&station!=null)ids.putIfAbsent(station,k);
            }else if("programme".equals(x.getName())){
                String id=x.getAttributeValue(null,"channel");key=id==null?null:ids.get(id);
                if(key==null&&id!=null)key=want.get(norm(id));
                if(key==null)continue;
                begin=when(fmt,local(id,x.getAttributeValue(null,"start")));end=when(fmt,local(id,x.getAttributeValue(null,"stop")));
                if(begin<=0||end<=begin||end<=now||begin>now+86400000||!seen.add(key+begin))key=null;
            }else if(key!=null&&"title".equals(x.getName())){
                String title=x.nextText().trim().replaceAll("\\s+"," ");
                out.append(key).append('\t').append(begin).append('\t').append(end).append('\t').append(title,0,Math.min(100,title.length())).append('\n');
                key=null;if(out.length()>750000)break;
            }
        }
        return out.toString();
    }
    private HashMap<String,ArrayList<String[]>> epg;
    private ArrayList<String[]> rows(int n){
        if(epg==null){
            epg=new HashMap<>();
            for(String row:guide.getString("epg","").split("\n")){String[] f=row.split("\t",4);if(f.length==4)epg.computeIfAbsent(f[0],k->new ArrayList<>()).add(f);}
        }
        return epg.get(key(n));
    }
    /** {current, next, share of the current one already shown in percent}. */
    private String[] show(int n){
        String current="",next="",part="0";long now=System.currentTimeMillis(),min=Long.MAX_VALUE;
        ArrayList<String[]> rows=rows(n);
        if(rows!=null)for(String[] f:rows)try{
            long t=Long.parseLong(f[1]),end=Long.parseLong(f[2]);
            if(t<=now&&now<end){current=f[3];part=Long.toString((now-t)*100/(end-t));}
            if(t>now&&t<min){next=clock(t)+"  "+f[3];min=t;}
        }catch(NumberFormatException ignored){}
        return new String[]{current,next,part};
    }
    private static String clock(long t){return new SimpleDateFormat("HH:mm",Locale.ROOT).format(new Date(t));}
    int part(int n){return Integer.parseInt(show(n)[2]);}
    /** Coming programmes, one per line. */
    String later(int n,int max){
        ArrayList<String[]> rows=rows(n);if(rows==null)return "";
        rows=new ArrayList<>(rows);rows.sort((x,y)->Long.compare(Long.parseLong(x[1]),Long.parseLong(y[1])));
        StringBuilder out=new StringBuilder();long now=System.currentTimeMillis();int k=0;
        for(String[] f:rows){long t=Long.parseLong(f[1]);if(t>now&&k++<max)out.append(clock(t)).append("   ").append(f[3]).append('\n');}
        return out.toString();
    }
    String playing(int n){return show(n)[0];}
    String now(int n){
        String[] s=show(n);
        return (s[0].isEmpty()?"":"Đang chiếu  ·  "+s[0])+(s[1].isEmpty()?"":"\nTiếp theo  ·  "+s[1]);
    }
}
