package vn.vela.tv;

import android.content.SharedPreferences;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.*;
import okhttp3.*;
import org.json.*;
import static vn.vela.tv.HayFeed.*;

/** A small snapshot of the newest dubbed titles. Never preload a video. */
final class NewDubbed extends HorizontalScrollView {
    private final Browser owner;
    private final LinearLayout row;
    private final TextView label;
    private final SharedPreferences prefs;
    private final Runnable tick=this::refresh;
    private Call request;
    private String shown="";
    private static final String TITLE="Phim Thuyết Minh  ·  Mới cập nhật";
    NewDubbed(Browser b,TextView heading){
        super(b);owner=b;label=heading;
        prefs=b.getSharedPreferences("hay.home",0);
        setHorizontalScrollBarEnabled(false);
        int x=Ui.dp(b,18),y=Ui.dp(b,7);setPadding(x,y,x,y);
        row=new LinearLayout(b);addView(row);Ui.open(this,row);
        display(prefs.getString("cards","[]"));
    }
    void start(){removeCallbacks(tick);post(tick);}
    void stop(){
        removeCallbacks(tick);
        if(request!=null){request.cancel();request=null;}
    }
    private void refresh(){
        if(!Updates.foreground||!isShown()||request!=null)return;
        long age=System.currentTimeMillis()-prefs.getLong("time",0);
        if(age>=0&&age<HayShelf.PERIOD&&!shown.equals("[]")){
            postDelayed(tick,HayShelf.PERIOD-age);return;
        }
        if(shown.equals("[]"))label.setText(TITLE+"  ·  Đang tải…");
        request=TvHay.HTTP.newCall(new Request.Builder().url(ROOT+"/phim-moi")
            .header("Accept-Language","vi-VN,vi;q=0.9").build());
        request.enqueue(new Callback(){
            public void onFailure(Call call,IOException error){finish(call,null);}
            public void onResponse(Call call,Response response){
                String result=null;
                try(Response r=response){
                    if(r.isSuccessful())result=latest(Guest.text(r,2000000));
                }catch(Exception ignored){}
                finish(call,result);
            }
        });
    }
    private void finish(Call call,String data){
        owner.runOnUiThread(()->{
            if(request!=call)return;
            request=null;
            if(data==null||data.equals("[]")){
                label.setText(TITLE+(shown.equals("[]")?"  ·  Chưa tải được":"  ·  Đã lưu"));
                postDelayed(tick,120000);return;
            }
            prefs.edit().putString("cards",data).putLong("time",System.currentTimeMillis()).apply();
            display(data);label.setText(TITLE);postDelayed(tick,HayShelf.PERIOD);
        });
    }
    private void display(String data){
        if(data.equals(shown))return;
        List<Film> cards=new ArrayList<>();
        try{
            JSONArray all=new JSONArray(data);
            for(int i=0;i<all.length();i++){
                JSONArray f=all.getJSONArray(i);
                cards.add(new Film(f.getString(0),f.getString(1),f.getString(2),f.getInt(3),1));
            }
        }catch(JSONException e){cards.clear();data="[]";}
        shown=data;
        View previous=row.findFocus();Object id=previous==null?null:previous.getTag();
        row.removeAllViews();
        for(Film film:cards){
            Poster p=card(film.name,"▶",film.id);
            p.setOnClickListener(v->owner.hay().instant(film,p::requestFocus));
            p.setOnLongClickListener(v->{owner.hay().episodesFor(film,p::requestFocus);return true;});
            if(!film.pic.isEmpty())Art.into(p.picture,film.pic,300);
        }
        Poster more=card("Xem tất cả","›","@more");
        more.setOnClickListener(v->owner.hay().page(ROOT+"/phim-moi",1));
        if(id!=null){
            View target=row.findViewWithTag(id);
            (target==null?row.getChildAt(0):target).requestFocus();
        }else scrollTo(0,0);
    }
    private Poster card(String name,String mark,String key){
        Poster p=new Poster(owner,134).alone();p.setTag(key);p.show(name,mark,0);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(Ui.dp(owner,110),-2);
        lp.rightMargin=Ui.dp(owner,10);row.addView(p,lp);return p;
    }
}
