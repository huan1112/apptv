package vn.vela.tv;
import android.content.*;
import android.widget.*;
import java.util.*;
final class Shelf extends HorizontalScrollView {
    final Browser owner;
    final LinearLayout row;
    final SharedPreferences prefs;
    boolean visible;
    TextView label;
    Shelf(Browser b){
        super(b);owner=b;prefs=b.getSharedPreferences("pins",0);
        row=new LinearLayout(b);addView(row);setHorizontalScrollBarEnabled(false);
        setPadding(dp(18),dp(6),dp(18),dp(6));Ui.open(this,row);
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
    static void icon(Button b,int id){
        android.graphics.drawable.Drawable d=b.getContext().getDrawable(id).mutate();
        int n=Ui.dp(b.getContext(),20);d.setBounds(0,0,n,n);d.setTintList(Ui.ink(Ui.GOLD));
        b.setCompoundDrawables(d,null,null,null);b.setCompoundDrawablePadding(Ui.dp(b.getContext(),10));
    }
    void refresh(){
        row.removeAllViews();
        List<String> names=new ArrayList<>(prefs.getAll().keySet());Collections.sort(names,String.CASE_INSENSITIVE_ORDER);
        for(String key:names){
            String url=prefs.getString(key,"");
            Button b=new Button(owner);Ui.card(b,Ui.PANEL,Ui.TEXT);b.setTextSize(15);b.setText(key);b.setMaxWidth(dp(260));icon(b,R.drawable.ic_film);
            b.setOnClickListener(v->owner.openPinned(url));
            b.setOnLongClickListener(v->{
                new android.app.AlertDialog.Builder(owner).setTitle("Bỏ ghim "+key+"?")
                    .setPositiveButton("Bỏ ghim",(d,i)->{prefs.edit().remove(key).apply();refresh();})
                    .setNegativeButton("Hủy",null).show();return true;
            });
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(54));p.rightMargin=dp(10);row.addView(b,p);
        }
        Button add=new Button(owner);Ui.card(add,Ui.INK,Ui.MUTED);add.setText("＋  Thêm thư mục Drive");add.setTextSize(15);
        add.setOnClickListener(v->owner.pasteLink());row.addView(add,new LinearLayout.LayoutParams(-2,dp(54)));
        setVisibility(visible?VISIBLE:GONE);if(label!=null)label.setVisibility(getVisibility());
    }
}
