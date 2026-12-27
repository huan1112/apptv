package vn.vela.tv;
import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import okhttp3.*;
final class Index {
    final Browser b;
    final SharedPreferences db;
    private final ExecutorService thread=Executors.newSingleThreadExecutor();
    private volatile boolean stop;
    private volatile Call active;
    private volatile boolean busy;
    Index(Browser owner){b=owner;db=b.getSharedPreferences("drive_index",0);}
    void close(){stop=true;if(active!=null)active.cancel();thread.shutdownNow();}
    List<PublicDrive> pins(){
        List<PublicDrive> l=new ArrayList<>();
        for(Object s:b.getSharedPreferences("pins",0).getAll().values()){
            PublicDrive f=PublicDrive.parse(s.toString());
            if(f!=null&&f.folder)l.add(new PublicDrive(f.id,f.key,b.shelf.name(s.toString()),true));
        }
        return l;
    }
    List<PublicDrive> cached(PublicDrive dir){
        List<PublicDrive> items=new ArrayList<>();
        try{
            JSONArray a=new JSONArray(db.getString(dir.id,"[]"));
            for(int i=0;i<a.length();i++){
                JSONArray v=a.getJSONArray(i);
                items.add(new PublicDrive(v.getString(0),v.getString(1),v.getString(2),v.getBoolean(3)));
            }
        }catch(Exception ignored){}
        return items.isEmpty()?Catalog.read(dir.id):items;
    }
    synchronized void put(PublicDrive dir,List<PublicDrive> items){
        if(items.isEmpty()||items.size()>3000||dir.key.length()>0)return;
        JSONArray a=new JSONArray();
        for(PublicDrive f:items)a.put(new JSONArray().put(f.id).put(f.key).put(f.title).put(f.folder));
        SharedPreferences.Editor ed=db.edit();
        Set<String> keys=db.getAll().keySet();
        if(!db.contains(dir.id)&&keys.size()>=64)ed.remove(keys.iterator().next());
        ed.putString(dir.id,a.toString()).apply();
    }
    private LinkedHashMap<String,PublicDrive> library(List<PublicDrive> roots){
        LinkedHashMap<String,PublicDrive> all=new LinkedHashMap<>();
        ArrayDeque<PublicDrive> queue=new ArrayDeque<>(roots);Set<String> seen=new HashSet<>();
        while(!queue.isEmpty()&&seen.size()<80&&all.size()<6000){
            PublicDrive dir=queue.remove();if(!seen.add(dir.id))continue;
            List<PublicDrive> items=cached(dir);
            for(PublicDrive f:items){
                all.put(f.id,f);if(f.folder)queue.add(f);
            }
        }
        return all;
    }
    void search(String key,java.util.function.Consumer<List<PublicDrive>> callback){
        List<PublicDrive> roots=pins();
        thread.execute(()->{
            if(stop)return;
            List<PublicDrive> rows=new ArrayList<>(library(roots).values()),hits=new ArrayList<>();
            for(PublicDrive root:roots)if(root.title!=null)rows.add(root);
            List<Smart> titles=Smart.batch(rows);
            for(int i=0;i<rows.size()&&hits.size()<80;i++)if(titles.get(i).matches(key))hits.add(rows.get(i));
            b.runOnUiThread(()->{if(!stop&&!b.isFinishing())callback.accept(hits);});
        });
    }
    void list(boolean fresh){collect(-1,fresh);}
    void collection(int mode){collect(mode,false);}
    private volatile int generation;
    private void collect(int mode,boolean fresh){
        int seq=++generation;
        List<PublicDrive> roots=pins();
        thread.execute(()->{
        if(stop||generation!=seq)return;
        LinkedHashMap<String,PublicDrive> all=library(roots);
        Set<String> recent=b.getSharedPreferences("newfilms",0).getAll().keySet();
        Set<String> watched=new HashSet<>();
        for(History.Entry entry:History.read(b))if(entry.pos==0)watched.add(entry.link);
        List<PublicDrive> movies=new ArrayList<>(all.values());
        if(mode>=0){
            List<Smart> meta=Smart.batch(movies);
            for(int i=movies.size()-1;i>=0;i--){
                PublicDrive f=movies.get(i);
                if(f.folder||!(mode==0?recent.contains(f.id):mode==4?watched.contains(f.page()):(meta.get(i).flags&(1<<(mode-1)))!=0))movies.remove(i);
            }
        }
        b.runOnUiThread(()->{
        if(stop||generation!=seq||b.isFinishing()||!b.hasWindowFocus())return;
        if(all.isEmpty()){if(fresh)Quick.say(b,"Chưa đọc được danh sách. Hãy ghim thư mục Drive công khai.");else scan(true);return;}
        if(movies.isEmpty()){Quick.say(b,"Chưa có phim phù hợp. Thử quét kho hoặc mở thư mục đã ghim.");return;}
        b.guest().results(movies);
        });
        });
    }
    void scan(boolean deep){
        if(busy){Quick.say(b,"Đang cập nhật thư mục");return;}
        ArrayDeque<PublicDrive> queue=new ArrayDeque<>(pins());
        if(queue.isEmpty()){if(deep)Quick.say(b,"Hãy ghim thư mục Drive trước");return;}
        if(deep)Quick.say(b,"Đang quét tối đa 80 thư mục. Bạn vẫn có thể dùng ứng dụng.");
        busy=true;
        thread.execute(()->{
            int ok=0,added=0;Set<String> seen=new HashSet<>();
            long until=SystemClock.elapsedRealtime()+(deep?240000:35000);
            while(!stop&&!queue.isEmpty()&&seen.size()<(deep?80:12)&&SystemClock.elapsedRealtime()<until){
                PublicDrive dir=queue.remove();if(!seen.add(dir.id))continue;
                List<PublicDrive> old=cached(dir),items=old;
                try{
                    items=DriveList.fetch(Guest.HTTP,dir,c->{active=c;c.timeout().timeout(15,TimeUnit.SECONDS);});ok++;
                    Set<String> ids=new HashSet<>();for(PublicDrive f:old)ids.add(f.id);
                    SharedPreferences recent=b.getSharedPreferences("newfilms",0);
                    SharedPreferences.Editor ed=recent.edit();
                    int count=0;
                    for(PublicDrive f:items)if(!f.folder&&!ids.contains(f.id)&&count++<120){
                        added++;ed.putLong(f.id,System.currentTimeMillis());
                    }
                    ed.apply();
                    if(recent.getAll().size()>300){
                        Map<String,?> records=recent.getAll();List<String> sorted=new ArrayList<>(records.keySet());
                        sorted.sort(Comparator.comparingLong(k->recent.getLong(k,0)));
                        SharedPreferences.Editor drop=recent.edit();
                        for(int i=0;i<sorted.size()-300;i++)drop.remove(sorted.get(i));drop.apply();
                    }
                    put(dir,items);
                }catch(Exception ignored){}
                if(deep)for(PublicDrive f:items)if(f.folder)queue.add(f);
            }
            busy=false;if(stop)return;
            if(ok>0)Quick.settings(b).edit().putLong("scanned",System.currentTimeMillis()).apply();
            final int n=ok,total=added;
            b.runOnUiThread(()->{
                if(stop)return;
                if(deep||total>0)Quick.say(b,"Đã đọc "+n+" thư mục · "+total+" mục mới");
                if(deep&&b.hasWindowFocus())list(true);
            });
        });
    }
}
