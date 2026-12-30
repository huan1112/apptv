package vn.vela.tv;

import android.app.*;
import android.content.*;
import android.net.Uri;
import org.json.*;
import java.util.*;

final class History {
    interface Start {void run(long position);}
    static final class Entry {
        final String link,title;
        final long pos,duration,stamp;
        Entry(String link,String title,long pos,long duration){
            this(link,title,pos,duration,System.currentTimeMillis());
        }
        Entry(String link,String title,long pos,long duration,long stamp){
            this.stamp=stamp;this.link=link;this.title=title;this.pos=pos;this.duration=duration;
        }
        @Override public String toString(){
            return title+"    •    "+(pos==0?"Đã xem":Quick.clock(pos))+(duration>0?" / "+Quick.clock(duration):"");
        }
    }
    static final int LIMIT=40;
    static List<Entry> decode(String text){
        ArrayList<Entry> list=new ArrayList<>();
        try{
            JSONArray all=new JSONArray(text);
            for(int i=0;i<all.length() && list.size()<LIMIT;i++){
                JSONArray a=all.getJSONArray(i);
                list.add(new Entry(a.getString(0),a.getString(1),a.getLong(2),a.getLong(3),a.optLong(4,0)));
            }
        }catch(JSONException ignored){}
        return list;
    }
    static String encode(List<Entry> list){
        JSONArray all=new JSONArray();
        for(Entry e:list)all.put(new JSONArray().put(e.link).put(e.title).put(e.pos).put(e.duration).put(e.stamp));
        return all.toString();
    }
    static void update(List<Entry> list,Entry item){
        list.removeIf(old->old.link.equals(item.link));list.add(0,item);
        while(list.size()>LIMIT)list.remove(list.size()-1);
    }
    static List<Entry> read(Context c){return decode(Quick.settings(c).getString("history","[]"));}
    static void write(Context c,List<Entry> list){Quick.settings(c).edit().putString("history",encode(list)).apply();}
    static String safe(String link){
        if(link==null||link.length()>4096)return null;
        Uri u=Uri.parse(link);
        if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null)return null;
        if("drive.usercontent.google.com".equalsIgnoreCase(u.getHost()))return null;
        PublicDrive drive=PublicDrive.parse(link);
        if(drive!=null)return drive.page();
        if(HayFeed.saved(link)!=null)return link;
        if(u.getQuery()!=null && !"1drv.ms".equalsIgnoreCase(u.getHost()))return null;
        return u.buildUpon().fragment(null).build().toString();
    }
    static String name(String link,String supplied){
        if(supplied!=null&&!supplied.isEmpty()&&!supplied.equals("Video Drive"))return supplied;
        PublicDrive d=PublicDrive.parse(link);
        if(d!=null)return "Drive • "+d.id.substring(0,8);
        Uri u=Uri.parse(link);String part=u.getLastPathSegment();
        return part==null?u.getHost():part;
    }
    static void save(Activity a,long pos,long duration,boolean ended){
        if(!Quick.settings(a).getBoolean("remember",true))return;
        Intent i=a.getIntent();String url=i.getStringExtra("historyLink");
        save(a,url,i.getStringExtra("historyTitle"),pos,duration,ended);
    }
    static void save(Activity a,String url,String title,long pos,long duration,boolean ended){
        if(!Quick.settings(a).getBoolean("remember",true)||url==null||(!ended&&pos<1000))return;
        long point=ended || (duration>0 && duration-pos<Math.min(8000,duration/20))?0:pos;
        List<Entry> list=read(a);
        update(list,new Entry(url,title,point,Math.max(0,duration)));
        write(a,list);
    }
    /** Picking a film plays it: carry on where it stopped. The player menu has "Xem từ đầu". */
    static void ask(Activity a,Entry entry,Start start){
        if(entry.pos>0&&Quick.settings(a).getBoolean("choose",true)){
            new AlertDialog.Builder(a).setTitle(entry.title)
                .setPositiveButton("Xem tiếp · "+Quick.clock(entry.pos),(d,i)->start.run(entry.pos))
                .setNegativeButton("Từ đầu",(d,i)->start.run(0)).show();return;
        }
        if(entry.pos>0)Quick.say(a,"Xem tiếp từ "+Quick.clock(entry.pos)+"  ·  bấm ↓ nếu muốn xem từ đầu");
        start.run(Math.max(0,entry.pos));
    }
    static void show(Browser a){
        List<Entry> entries=read(a);
        if(entries.isEmpty()){Quick.say(a,"Chưa có lịch sử xem");return;}
        String[] titles=new String[entries.size()];
        for(int i=0;i<entries.size();i++)titles[i]=entries.get(i).toString();
        new AlertDialog.Builder(a).setTitle("Lịch sử xem   •   "+entries.size())
            .setItems(titles,(d,i)->{
                Entry e=entries.get(i);
                ask(a,e,pos->a.replay(e,pos));
            }).setNeutralButton("Xóa một mục",(d,i)->new AlertDialog.Builder(a).setTitle("Chọn mục muốn xóa")
                .setItems(titles,(x,j)->{entries.remove(j);write(a,entries);a.updateHome();}).show())
            .setPositiveButton("Xóa hết",(d,i)->new AlertDialog.Builder(a).setTitle("Xóa toàn bộ lịch sử xem?")
                .setPositiveButton("Xóa",(x,j)->{Quick.settings(a).edit().remove("history").apply();a.updateHome();}).setNegativeButton("Hủy",null).show())
            .setNegativeButton("Đóng",null).show();
    }
}
