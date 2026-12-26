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
    void list(boolean fresh){
        LinkedHashMap<String,PublicDrive> all=new LinkedHashMap<>();
        ArrayDeque<PublicDrive> queue=new ArrayDeque<>(pins());Set<String> seen=new HashSet<>();
        while(!queue.isEmpty()&&seen.size()<80&&all.size()<6000){
            PublicDrive dir=queue.remove();if(!seen.add(dir.id))continue;
            List<PublicDrive> items=cached(dir);
            for(PublicDrive f:items){
                all.put(f.id,f);if(f.folder)queue.add(f);
            }
        }
        if(all.isEmpty()){if(fresh)Quick.say(b,"Chưa đọc được danh sách. Hãy ghim thư mục Drive công khai.");else scan(true);return;}
        b.guest().results(new ArrayList<>(all.values()));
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
                    if(!old.isEmpty())for(PublicDrive f:items)if(!ids.contains(f.id))added++;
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
