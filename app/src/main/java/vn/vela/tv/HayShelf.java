package vn.vela.tv;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.view.*;
import android.widget.*;
import org.json.JSONArray;
import java.util.List;
import static vn.vela.tv.HayFeed.*;

final class HayShelf {
    static final String[] PATH={"/phim-moi","/phim-bo","/phim-le","/short-drama"};
    static final String[] NAME={"Mới cập nhật","Phim bộ","Phim lẻ","Short Drama"};
    static final long PERIOD=15*60*1000L;
    final TvHay hay;
    final Browser b;
    final int seq;
    final Dialog window;
    final LinearLayout[] rows=new LinearLayout[PATH.length];
    final TextView status,feature,detail;
    final ImageView cover,backdrop;
    Film selected;
    final LinearLayout body;
    final Runnable timer=()->refresh(false);
    HayShelf(TvHay owner,int generation){
        hay=owner;b=owner.b;seq=generation;
        window=new Dialog(b,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        LinearLayout root=column();root.setBackgroundColor(Ui.INK);
        LinearLayout nav=new LinearLayout(b);nav.setGravity(Gravity.CENTER_VERTICAL);nav.setPadding(dp(18),dp(6),dp(14),dp(6));
        nav.addView(Ui.text(b,"VELA   /   Kho phim    ",18,Ui.GOLD,Ui.MEDIUM));
        action(nav,"Tìm phim",hay::search);
        action(nav,"Làm mới",()->hay.shelves(true));
        action(nav,"Trang web",()->hay.web(ROOT+"/",hay::menu));
        action(nav,"Đóng",hay::cancel);
        HorizontalScrollView toolbar=new HorizontalScrollView(b);toolbar.addView(nav);root.addView(toolbar);
        status=Ui.text(b,"Đang mở kho phim…",12,Ui.MUTED,Ui.MEDIUM);
        status.setPadding(dp(20),0,0,0);root.addView(status);
        ScrollView scroll=new ScrollView(b);body=column();scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        FrameLayout stage=new FrameLayout(b);
        backdrop=new ImageView(b);backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        stage.addView(backdrop,-1,-1);
        LinearLayout spotlight=new LinearLayout(b);spotlight.setGravity(Gravity.CENTER_VERTICAL);
        spotlight.setBackground(new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xff10141c,0xec10141c,0x5510141c}));
        cover=new ImageView(b);cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        spotlight.addView(cover,new LinearLayout.LayoutParams(dp(86),dp(118)));
        LinearLayout info=column();info.setPadding(dp(18),0,dp(12),0);
        detail=Ui.text(b,"VELA   /   PHIM MỚI",12,Ui.GOLD,Ui.MEDIUM);
        info.addView(detail);
        feature=Ui.text(b,"Chọn phim để xem",22,Ui.TEXT,Ui.MEDIUM);
        info.addView(feature,new LinearLayout.LayoutParams(-1,dp(42)));
        LinearLayout actions=new LinearLayout(b);
        action(actions,"▶  Phát",()->{if(selected!=null)hay.instant(selected,hay::menu);else hay.search();});
        action(actions,"Chọn tập",()->{if(selected!=null)hay.episodesFor(selected,hay::menu);else hay.search();});
        info.addView(actions);spotlight.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams hero=new LinearLayout.LayoutParams(-1,dp(118));
        hero.setMargins(dp(18),dp(10),dp(18),0);stage.addView(spotlight,-1,-1);body.addView(stage,hero);
        for(int i=0;i<PATH.length;i++){
            final int k=i;
            LinearLayout head=new LinearLayout(b);head.setPadding(dp(20),dp(9),dp(18),0);
            head.addView(Ui.text(b,NAME[i],17,Ui.TEXT,Ui.MEDIUM),new LinearLayout.LayoutParams(0,dp(40),1));
            action(head,"Xem tất cả  ›",()->hay.page(ROOT+PATH[k],1));
            body.addView(head);
            HorizontalScrollView rail=new HorizontalScrollView(b);rail.setHorizontalScrollBarEnabled(false);
            rail.setPadding(dp(18),dp(8),dp(18),dp(6));
            rows[i]=new LinearLayout(b);Ui.open(rail,rows[i]);rail.addView(rows[i]);body.addView(rail);
        }
        window.setContentView(root);
        window.setOnCancelListener(d->hay.cancel());
        window.setOnDismissListener(d->body.removeCallbacks(timer));
    }
    void highlight(Film film){
        selected=film;feature.setText(film.name);
        detail.setText(track(film.lang)+(film.year>0?"   /   "+film.year:""));
        backdrop.setImageDrawable(null);
        Art.film(cover,film,360,()->{
            if(selected==film&&cover.getDrawable()!=null){
                android.graphics.drawable.Drawable.ConstantState copy=cover.getDrawable().getConstantState();
                if(copy!=null)backdrop.setImageDrawable(copy.newDrawable());
            }
        });
    }
    int dp(int i){return Ui.dp(b,i);}
    LinearLayout column(){LinearLayout v=new LinearLayout(b);v.setOrientation(LinearLayout.VERTICAL);return v;}
    void action(LinearLayout bar,String name,Runnable click){
        Button v=new Button(b);Ui.card(v,Ui.PANEL,Ui.TEXT);v.setText(name);v.setTextSize(14);
        v.setOnClickListener(x->click.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(40));p.leftMargin=dp(8);bar.addView(v,p);
    }
    void open(boolean force){window.show();body.post(()->refresh(force));}
    void refresh(boolean force){
        if(!hay.alive(seq))return;
        if(!window.isShowing()||!Updates.foreground||b.isFinishing()){
            body.postDelayed(timer,60000);return;
        }
        hay.worker.submit(()->{
            SharedPreferences prefs=b.getSharedPreferences("hay.shelves",0);
            int failed=0;
            for(int i=0;i<PATH.length;i++)render(i,prefs.getString(PATH[i],"[]"));
            for(int i=0;i<PATH.length&&hay.alive(seq);i++){
                String key=PATH[i],old=prefs.getString(key,"[]");
                long age=System.currentTimeMillis()-prefs.getLong(key+".art_v2_time",0);
                if(!force&&age>=0&&age<PERIOD&&!old.equals("[]"))continue;
                try{
                    String page=hay.read(seq,ROOT+key);
                    List<Film> fresh=films(page);
                    if(fresh.isEmpty()){
                        if(!emptyPage(page))throw new java.io.IOException();
                        final int k=i;
                        hay.post(seq,()->{
                            LinearLayout row=rows[k];
                            if(row.getChildCount()==0)row.addView(Ui.text(b,"Hiện chưa có phim trong mục này",14,Ui.MUTED,Ui.MEDIUM));
                        });
                        continue;
                    }
                    JSONArray data=new JSONArray(),prev=new JSONArray(old);
                    for(Film f:fresh)data.put(new JSONArray().put(f.id).put(f.name).put(f.pic==null?"":f.pic).put(f.year).put(f.lang));
                    for(int j=0;j<prev.length();j++)data.put(prev.get(j));
                    String merged=Core.shelf(data.toString());
                    if(merged.equals("[]"))throw new java.io.IOException();
                    if(!hay.alive(seq))return;
                    prefs.edit().putString(key,merged).putLong(key+".art_v2_time",System.currentTimeMillis()).apply();
                    if(!old.equals(merged))render(i,merged);
                }catch(Exception e){failed++;}
            }
            String note=failed==0?"Tự cập nhật mỗi 15 phút khi mở kho phim":"Chưa làm mới được "+failed+" mục  ·  Giữ danh sách đã lưu";
            hay.post(seq,()->{status.setText(note);body.postDelayed(timer,PERIOD);});
        });
    }
    void render(int k,String data){
        if(data.equals("[]"))return;
        hay.post(seq,()->{
            LinearLayout row=rows[k];
            if(data.equals(row.getTag()))return;
            View focused=row.findFocus();Object key=focused==null?null:focused.getTag();
            row.removeAllViews();
            try{
                JSONArray items=new JSONArray(data);
                for(int i=0;i<items.length();i++){
                    JSONArray f=items.getJSONArray(i);
                    Film film=new Film(f.getString(0),f.getString(1),f.getString(2),f.getInt(3),f.getInt(4));
                    Poster p=new Poster(b,144).alone();p.setTag(film.id);
                    p.show(film.name,"▶",0);
                    if(selected==null||selected.id.equals(film.id))highlight(film);
                    View.OnFocusChangeListener lift=p.getOnFocusChangeListener();
                    p.setOnFocusChangeListener((v,on)->{
                        if(lift!=null)lift.onFocusChange(v,on);
                        if(on)highlight(film);
                    });
                    p.setOnClickListener(v->{if(film.lang!=0)hay.instant(film,hay::menu);else hay.episodesFor(film,hay::menu);});
                    p.setOnLongClickListener(v->{hay.episodesFor(film,hay::menu);return true;});
                    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(116),-2);lp.rightMargin=dp(9);
                    row.addView(p,lp);
                    Art.film(p.picture,film,300,null);
                    if(film.id.equals(key))p.requestFocus();
                }
                action(row,"Xem tất cả  ›",()->hay.page(ROOT+PATH[k],1));
                row.setTag(data);
                if(key!=null&&!row.hasFocus()&&row.getChildCount()>0)row.getChildAt(0).requestFocus();
            }catch(org.json.JSONException ignored){}
        });
    }
}
