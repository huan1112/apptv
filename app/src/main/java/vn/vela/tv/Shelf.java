package vn.vela.tv;
import android.content.*;
import android.widget.*;
import java.util.*;
final class Shelf extends HorizontalScrollView {
    static final String ROOT="https://drive.google.com/drive/folders/18dpeUzn7emXhJ2pGNNgNXVHuHewF32xY";
    final Browser owner;
    final LinearLayout row;
    final SharedPreferences prefs;
    boolean visible;
    TextView label;
    Shelf(Browser b){
        super(b);owner=b;prefs=b.getSharedPreferences("pins",0);
        row=new LinearLayout(b);addView(row);setHorizontalScrollBarEnabled(false);
        setPadding(dp(18),dp(6),dp(18),dp(6));Ui.open(this,row);
        // The built-in collection is pinned once. Unpinning it is respected.
        if(!Quick.settings(b).getBoolean("collection7",false)){
            if(prefs.getAll().size()<12&&name(ROOT)==null)prefs.edit().putString("HHTQ 4K",ROOT).apply();
            Quick.settings(b).edit().putBoolean("collection7",true).apply();
        }
    }
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    String name(String url){
        PublicDrive f=PublicDrive.parse(url);
        for(String key:prefs.getAll().keySet()){
            String raw=prefs.getString(key,"");
            PublicDrive g=PublicDrive.parse(raw);
            if(raw.equals(url)||(f!=null&&g!=null&&f.folder==g.folder&&f.id.equals(g.id)))return key;
        }return null;
    }
    void toggle(PublicDrive f){
        String old=name(f.page());
        if(old!=null){prefs.edit().remove(old).apply();Quick.say(owner,"Đã bỏ ghim "+old);}
        else{
            if(prefs.getAll().size()>=12){Quick.say(owner,"Đã đủ 12 mục. Hãy bỏ ghim một mục trước.");return;}
            String base=f.title.trim();if(base.length()>56)base=base.substring(0,56);
            String key=base;for(int i=2;prefs.contains(key);i++)key=base+" ("+i+")";
            prefs.edit().putString(key,f.page()).apply();Quick.say(owner,"Đã ghim "+key);
        }
        refresh();
    }
    void refresh(){
        row.removeAllViews();
        List<String> names=new ArrayList<>(prefs.getAll().keySet());Collections.sort(names,String.CASE_INSENSITIVE_ORDER);
        for(String key:names){
            String url=prefs.getString(key,"");
            Poster b=new Poster(owner,76).alone();PublicDrive target=PublicDrive.parse(url);
            b.show(key,target==null?"↗":target.folder?"▤":"▶",0);if(target!=null)Art.cover(b.picture,target,owner.index);
            b.setOnClickListener(v->owner.openPinned(url));
            b.setOnLongClickListener(v->{
                new android.app.AlertDialog.Builder(owner).setTitle("Bỏ ghim "+key+"?")
                    .setPositiveButton("Bỏ ghim",(d,i)->{prefs.edit().remove(key).apply();refresh();})
                    .setNegativeButton("Hủy",null).show();return true;
            });
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(146),-2);p.rightMargin=dp(10);row.addView(b,p);
        }
        Poster add=new Poster(owner,76).alone();add.show("Thêm thư mục Drive","＋",0);
        add.setOnClickListener(v->owner.pasteLink());row.addView(add,new LinearLayout.LayoutParams(dp(146),-2));
        setVisibility(visible?VISIBLE:GONE);if(label!=null)label.setVisibility(getVisibility());
    }
}
