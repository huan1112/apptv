package vn.vela.tv;

import android.app.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import okhttp3.*;

final class Guest {
    private final Browser owner;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    static final OkHttpClient HTTP=new OkHttpClient.Builder().followSslRedirects(false)
        .connectTimeout(12,TimeUnit.SECONDS).readTimeout(25,TimeUnit.SECONDS).build();
    // Only anonymous download cookies, scoped to this one host and kept in memory.
    static final class DownloadCookies implements CookieJar {
        private final Map<String,Cookie> jar=new LinkedHashMap<>();
        private boolean accepts(HttpUrl u){
            return u.isHttps()&&u.port()==443&&u.host().equals("drive.usercontent.google.com");
        }
        synchronized void clear(){jar.clear();}
        public synchronized void saveFromResponse(HttpUrl u,List<Cookie> cookies){
            if(!accepts(u))return;
            for(Cookie c:cookies){
                String k=c.name()+"\n"+c.path();
                if(c.expiresAt()<=System.currentTimeMillis())jar.remove(k);
                else if(jar.size()<24||jar.containsKey(k))jar.put(k,c);
            }
        }
        public synchronized List<Cookie> loadForRequest(HttpUrl u){
            List<Cookie> out=new ArrayList<>();
            if(accepts(u))for(Cookie c:jar.values())
                if(c.expiresAt()>System.currentTimeMillis()&&c.matches(u))out.add(c);
            return out;
        }
    }
    static final DownloadCookies DOWNLOAD=new DownloadCookies();
    private final OkHttpClient client=HTTP.newBuilder()
        .cookieJar(DOWNLOAD).followSslRedirects(false)
        .connectTimeout(12,TimeUnit.SECONDS).readTimeout(22,TimeUnit.SECONDS)
        .callTimeout(45,TimeUnit.SECONDS).build();
    private Dialog dialog;
    private volatile int generation;
    private volatile Call current;
    Guest(Browser owner){this.owner=owner;}
    private void cancel(){
        generation++;Call call=current;if(call!=null)call.cancel();
        if(dialog!=null){dialog.dismiss();dialog=null;}
    }
    void destroy(){cancel();worker.shutdownNow();DOWNLOAD.clear();}
    private void show(AlertDialog.Builder builder){
        if(dialog!=null)dialog.dismiss();
        dialog=builder.setOnCancelListener(d->up()).show();
    }
    private void ui(int n,Runnable r){
        owner.runOnUiThread(()->{
            if(n==generation&&!owner.isFinishing()&&!owner.isDestroyed())r.run();
        });
    }
    boolean open(String url){
        PublicDrive target=PublicDrive.parse(url);
        if(target==null)return false;
        parents.clear();
        String label=owner.shelf.name(url);
        if(target.folder && label!=null)target=new PublicDrive(target.id,target.key,label,true);
        requested=-1;load(target);return true;
    }
    private final Deque<Runnable> parents=new ArrayDeque<>();
    private long requested=-1;
    private List<PublicDrive> series=Collections.emptyList();
    private PublicDrive parentDir;
    void results(List<PublicDrive> rows){
        cancel();parents.clear();requested=-1;
        choose(new PublicDrive("","", "Tìm toàn kho",true),rows);
    }
    void next(PublicDrive f){requested=-1;load(f);}
    void attach(android.content.Intent intent,String url){
        PublicDrive cur=PublicDrive.parse(url);
        if(cur==null||parentDir==null||parentDir.id.isEmpty())return;
        for(PublicDrive f:series)if(f.id.equals(cur.id)){
            intent.putExtra("series",parentDir.id);
            PublicDrive nxt=Episodes.next(series,f);
            if(nxt!=null)intent.putExtra("next",nxt.page()).putExtra("nextName",nxt.title);
            return;
        }
    }
    // Fresh listings of this session, UI thread only.
    private final LinkedHashMap<String,List<PublicDrive>> folders=new LinkedHashMap<>(16,.75f,true);
    private final Map<String,Long> times=new HashMap<>();
    private final Set<String> partial=new HashSet<>();
    private String badge(PublicDrive dir){
        return dir.id.isEmpty()?"Chỉ mục":partial.contains(dir.id)?"Chưa đủ, mở bằng Tài khoản để xem hết":folders.containsKey(dir.id)?"Drive":"Đã lưu";
    }
    private void keep(PublicDrive dir,DriveList.Rows entries){
        if(entries.partial)partial.add(dir.id);else partial.remove(dir.id);
        owner.index.put(dir,entries);
        folders.put(dir.id,entries);times.put(dir.id,android.os.SystemClock.elapsedRealtime());
        if(folders.size()>12){String old=folders.keySet().iterator().next();folders.remove(old);times.remove(old);}
    }
    private List<PublicDrive> latest(PublicDrive dir,List<PublicDrive> entries){
        List<PublicDrive> l=folders.get(dir.id);return l==null?entries:l;
    }
    private static boolean same(List<PublicDrive> a,List<PublicDrive> b){
        if(a.size()!=b.size())return false;
        for(int i=0;i<a.size();i++)if(!a.get(i).id.equals(b.get(i).id)||!a.get(i).title.equals(b.get(i).title))return false;
        return true;
    }
    // Saved rows are shown at once, then always checked against Drive.
    private void revalidate(PublicDrive dir,List<PublicDrive> shown){
        int n=generation;
        worker.submit(()->{
            if(n!=generation)return;
            try{
                DriveList.Rows fresh=DriveList.fetch(client,dir,c->current=c);
                ui(n,()->{
                    if(fresh.isEmpty()&&!shown.isEmpty())return;
                    keep(dir,fresh);
                    if(dialog instanceof LibraryPanel&&dialog.isShowing())
                        ((LibraryPanel)dialog).update(same(shown,fresh)?shown:fresh,badge(dir));
                });
            }catch(Exception ignored){}
        });
    }
    void replay(PublicDrive item,String title,long pos){
        parents.clear();requested=pos;load(new PublicDrive(item.id,item.key,title,false));
    }
    private void load(PublicDrive item){
        if(!item.folder&&Quick.settings(owner).getBoolean("oauth."+item.id,false)){
            long pos=requested;requested=-1;cancel();account(item,pos);return;
        }
        load(item,false);
    }
    private void load(PublicDrive item,boolean refresh){
        cancel();int n=generation;
        if(item.folder && !refresh){
            List<PublicDrive> recent=folders.get(item.id);
            if(recent!=null&&android.os.SystemClock.elapsedRealtime()-times.get(item.id)<60000){choose(item,recent);return;}
            List<PublicDrive> saved=recent!=null?recent:owner.index.cached(item);
            if(!saved.isEmpty()){choose(item,saved);revalidate(item,saved);return;}
        }
        show(new AlertDialog.Builder(owner).setTitle(item.title)
            .setMessage(item.folder?"Đang đọc thư mục công khai…":"Đang kiểm tra tệp gốc…")
            .setNegativeButton("Hủy",(d,i)->up()));
        worker.submit(()->{
            try{
                if(item.folder){
                    DriveList.Rows entries=DriveList.fetch(client,item,c->current=c);
                    ui(n,()->{keep(item,entries);choose(item,entries);});
                    return;
                }
                if(n!=generation)return;
                DOWNLOAD.clear();
                Call task=client.newCall(probe(item.download()));current=task;
                if(n!=generation)return;
                try(Response response=task.execute()){
                    HttpUrl finalUrl=response.request().url();
                    if(finalUrl.host().equals("accounts.google.com")||response.code()==401)
                        throw new DriveList.Reason("Tệp chưa được chia sẻ công khai. Mở bằng mục Tài khoản nếu bạn có quyền xem.");
                    if(response.code()==404)throw new DriveList.Reason("Tệp đã bị xóa hoặc sai liên kết.");
                    if(response.code()==403||response.code()==429)throw new DriveList.Reason(LIMITED+"  (HTTP "+response.code()+")");
                    if(!response.isSuccessful())throw new DriveList.Reason("Drive trả về HTTP "+response.code());
                    String type=response.header("Content-Type","").toLowerCase(Locale.ROOT);
                    if(!type.startsWith("text/html")){
                        ui(n,()->start(item,item.download()));
                    }else{
                        if(!finalUrl.host().equals("drive.usercontent.google.com"))throw new DriveList.Reason(LIMITED);
                        String page=text(response,256*1024),url=item.confirmation(page);
                        if(url!=null){
                            // The player consumes the confirmation URL once. It already checks
                            // HTML, expired URLs and Range responses on the real media request.
                            ui(n,()->start(item,url));return;
                        }
                        // No form. Try Google's plain "download anyway" address before giving up:
                        // if the owner turned downloads off or the quota is used up, it says no as well.
                        String plain=item.download()+"&confirm=t";
                        if(PublicDrive.limit(PublicDrive.pageTitle(page))==null)ui(n,()->verify(item,plain));
                        else{String why=report(PublicDrive.pageTitle(page),response.code(),finalUrl.host());ui(n,()->drivePlayer(item,why));}
                    }
                }
            }catch(Exception e){
                String msg=e instanceof DriveList.Reason?e.getMessage():
                    e instanceof java.net.UnknownHostException?"Không tìm thấy máy chủ Drive. Kiểm tra Wi-Fi và DNS.":
                    e instanceof javax.net.ssl.SSLException?"Không xác thực được kết nối HTTPS. Kiểm tra ngày giờ TV và mạng.":
                    e instanceof java.io.InterruptedIOException?"Mạng phản hồi chậm. Hãy thử lại.":"Kiểm tra quyền chia sẻ, kết nối và hạn mức Drive.";
                ui(n,()->{
                    List<PublicDrive> saved=item.folder?latest(item,owner.index.cached(item)):Collections.emptyList();
                    if(!saved.isEmpty()){Quick.say(owner,"Chưa cập nhật được. Đang dùng danh sách đã lưu.");choose(item,saved);}
                    else if(!item.folder&&e instanceof DriveList.Reason)drivePlayer(item,msg);
                    else if(!item.folder)drivePlayer(item,msg);else unavailable(item,msg);
                });
            }
        });
    }
    private static final String LIMITED="Drive từ chối yêu cầu tệp gốc.";
    private static Request probe(String url){
        // Ask for the whole file as the player does; only the headers are read. Google can hand out
        // a small piece of a file whose download limit is used up and still refuse the player.
        return new Request.Builder().url(url).header("Range","bytes=0-").header("Accept-Encoding","identity")
            .header("User-Agent","VelaTV/1.5").build();
    }
    private static String report(String title,int code,String host){
        String limit=PublicDrive.limit(title);
        return (limit==null?"":limit+"\n\n")+(title.isEmpty()?"Google không ghi lý do":title)+"  ·  HTTP "+code+"  ·  "+host;
    }
    /** Null when Drive hands out the file, otherwise what it sent instead. */
    private String refusal(String url){
        try{
            Call task=client.newCall(probe(url));current=task;
            try(Response r=task.execute()){
                boolean web=r.header("Content-Type","").toLowerCase(Locale.ROOT).startsWith("text/html");
                if(r.isSuccessful()&&!web)return null;
                String title="";
                try{title=PublicDrive.pageTitle(text(r,256*1024));}catch(IOException ignored){}
                return report(title,r.code(),r.request().url().host());
            }
        }catch(Exception e){return null;}  // A network fault is for the player to report and retry.
    }
    /** Make sure Drive really hands out the file before the player opens it. */
    private void verify(PublicDrive item,String url){
        int n=generation;
        show(new AlertDialog.Builder(owner).setTitle(item.title).setMessage("Đang mở video…").setNegativeButton("Hủy",(d,i)->up()));
        worker.submit(()->{
            if(n!=generation)return;
            String why=refusal(url),good=url;
            if(why!=null){
                String plain=item.download()+"&confirm=t";
                if(n==generation&&!plain.equals(url)&&PublicDrive.limit(why)==null&&refusal(plain)==null){why=null;good=plain;}
            }
            String told=why,play=good;
            ui(n,()->{if(told==null)start(item,play);else drivePlayer(item,told);});
        });
    }
    // A preview is a different rendition. Never substitute it without a choice.
    void originalDenied(PublicDrive item,long pos,String why){
        requested=pos;drivePlayer(item,why);
    }
    private void drivePlayer(PublicDrive item,String why){
        long pos=requested;
        cancel();requested=-1;
        boolean strict=Quick.settings(owner).getBoolean("strict",false);
        show(new AlertDialog.Builder(owner).setTitle("Chưa mở được tệp gốc")
            .setMessage(why+"\n\nThử tài khoản Google có quyền tải tệp này. Bản xem trước có thể chỉ đạt 1080p và mất HDR.")
            .setPositiveButton("Bản gốc · Google",(d,i)->account(item,pos))
            .setNeutralButton("Thử lại",(d,i)->{requested=pos;load(item,false);})
            .setNegativeButton(strict?"Đóng":"Xem trước",(d,i)->{if(strict)up();else owner.browse(item.preview());}));
    }
    void account(PublicDrive item,long pos){
        String link=CloudRef.link(true,item.id);
        if(link==null){up();return;}
        owner.startActivityForResult(new android.content.Intent(owner,Cloud.class)
            .putExtra("resume",link).putExtra("shared",item.page()).putExtra("pos",pos),73);
    }
    static String version(android.content.Context c){
        try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}
        catch(Exception e){return "?";}
    }
    static String text(Response response,int max)throws IOException{return new String(data(response,max),java.nio.charset.StandardCharsets.UTF_8);}
    static byte[] data(Response response,int max)throws IOException{
        try(InputStream in=response.body().byteStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
            int count;byte[] part=new byte[16384];
            while((count=in.read(part))!=-1){
                if(data.size()+count>max)throw new IOException();
                data.write(part,0,count);
            }
            return data.toByteArray();
        }
    }
    private void choose(PublicDrive parent,List<PublicDrive> entries){
        choose(parent,entries,"",0);
    }
    private void choose(PublicDrive parent,List<PublicDrive> entries,String query,int index){
        if(dialog!=null)dialog.dismiss();
        boolean local=!parent.id.isEmpty();
        dialog=new LibraryPanel(owner,parent,entries,badge(parent),
            local,parents.isEmpty(),this::up,()->{if(local)load(parent,true);else owner.index.scan(true);},
            (file,i,q)->{
                if(parents.size()<48)parents.push(()->choose(parent,latest(parent,entries),q,i));
                if(!file.folder){parentDir=parent;series=latest(parent,entries);}
                load(file);
            },query,index);
        dialog.show();
    }
    private void up(){cancel();if(!parents.isEmpty())parents.pop().run();}
    void returnToFolder(){if(!parents.isEmpty())up();}
    private void unavailable(PublicDrive item,String message){
        show(new AlertDialog.Builder(owner).setTitle(item.title).setMessage(message+"\nVela TV "+version(owner))
            .setPositiveButton(item.folder?"Mở trang gốc":"Trình phát Drive",(d,i)->owner.browse(item.folder?item.page():item.preview()))
            .setNeutralButton("Thử lại",(d,i)->load(item)).setNegativeButton("Đóng",(d,i)->up()));
    }
    private void start(PublicDrive file,String url){cancel();
        if(requested>=0)owner.launch(url,file.page(),file.title,requested);
        else owner.play(url,file.page(),file.title);
        requested=-1;}
}
