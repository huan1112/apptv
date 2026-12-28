package vn.vela.tv;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.*;
import java.util.*;
import okhttp3.HttpUrl;
import org.json.*;

final class WebVisits {
    static final int MAX=150;
    static String clean(String raw){
        if(raw==null||raw.length()>4096)return null;
        HttpUrl u=HttpUrl.parse(raw);
        if(u==null||!u.isHttps()||!u.username().isEmpty()||!u.password().isEmpty())return null;
        String host=u.host(),path=u.encodedPath().toLowerCase(Locale.ROOT);
        if(host.equals("accounts.google.com")||host.equals("drive.usercontent.google.com")||
           host.equals("login.microsoftonline.com")||host.equals("login.live.com")||
           path.matches(".*(?:oauth|callback|sign[-_]?in|login|reset[-_]?password|/token|/auth/|\\.m3u8|\\.mpd).*"))return null;
        for(String k:u.queryParameterNames()){
            if(k.toLowerCase(Locale.ROOT).matches(".*(?:token|password|signature|session|resourcekey|secret|credential|auth|ticket|^code$|^key$|^sig$).*"))return null;
        }
        HttpUrl.Builder out=u.newBuilder().fragment(null).query(null);
        for(String k:new String[]{"q","query","keyword","search","page","v","id","view"}){
            String value=u.queryParameter(k);
            if(value!=null&&value.length()<=256)out.addQueryParameter(k,value);
        }
        return out.build().toString();
    }
    static JSONArray merge(JSONArray old,String url,String title,long time){
        JSONArray items=new JSONArray();
        if(title!=null){
            String label=title.trim();
            if(label.isEmpty()||label.startsWith("https://"))label=url;
            items.put(new JSONArray().put(url).put(label.substring(0,Math.min(160,label.length()))).put(time));
        }
        for(int i=0;i<old.length()&&items.length()<MAX;i++){
            JSONArray row=old.optJSONArray(i);
            if(row!=null&&!row.optString(0).equals(url))items.put(row);
        }
        return items;
    }
    static SharedPreferences prefs(Browser b){return b.getSharedPreferences("web.visits",0);}
    static JSONArray read(Browser b){
        try{return new JSONArray(prefs(b).getString("items","[]"));}catch(JSONException e){return new JSONArray();}
    }
    static void save(Browser b,String raw,String title){
        if(!prefs(b).getBoolean("record",true))return;
        String url=clean(raw);
        if(url!=null)prefs(b).edit().putString("items",merge(read(b),url,title==null?"":title,System.currentTimeMillis()).toString()).apply();
    }
    static void clear(Browser b){prefs(b).edit().remove("items").apply();}
    static void menu(Browser b){
        new AlertDialog.Builder(b).setTitle("Lịch sử").setItems(new String[]{"Lịch sử xem phim","Lịch sử duyệt web"},
            (d,i)->{if(i==0)History.show(b);else show(b);}).show();
    }
    static void show(Browser b){
        boolean on=prefs(b).getBoolean("record",true);
        JSONArray all=read(b);
        ArrayList<String> labels=new ArrayList<>(),urls=new ArrayList<>();
        java.text.DateFormat fmt=new java.text.SimpleDateFormat("dd/MM HH:mm",Locale.getDefault());
        for(int i=0;i<all.length();i++){
            JSONArray row=all.optJSONArray(i);if(row==null)continue;
            String url=clean(row.optString(0));if(url==null)continue;
            labels.add(row.optString(1)+"\n"+fmt.format(new Date(row.optLong(2)))+"   ·   "+HttpUrl.get(url).host());
            urls.add(url);
        }
        AlertDialog.Builder builder=new AlertDialog.Builder(b).setTitle("Lịch sử duyệt web  ·  "+labels.size())
            .setNegativeButton("Đóng",null)
            .setNeutralButton(on?"Tạm dừng lưu":"Bật lưu",(d,i)->{prefs(b).edit().putBoolean("record",!on).apply();show(b);});
        if(labels.isEmpty())builder.setMessage(on?"Chưa có trang đã lưu.":"Đang tạm dừng lưu lịch sử.");
        else builder.setItems(labels.toArray(new String[0]),(d,i)->b.browse(urls.get(i)))
            .setPositiveButton("Xóa tất cả",(d,i)->new AlertDialog.Builder(b).setTitle("Xóa lịch sử duyệt web?")
            .setPositiveButton("Xóa",(x,j)->{clear(b);show(b);}).setNegativeButton("Hủy",(x,j)->show(b)).show());
        AlertDialog dialog=builder.show();
        if(!labels.isEmpty())dialog.getListView().setOnItemLongClickListener((v,r,i,id)->{
            dialog.dismiss();
            new AlertDialog.Builder(b).setTitle("Xóa trang này?").setMessage(labels.get(i))
                .setPositiveButton("Xóa",(x,k)->{prefs(b).edit().putString("items",merge(read(b),urls.get(i),null,0).toString()).apply();show(b);})
                .setNegativeButton("Hủy",(x,k)->show(b)).show();return true;
        });
    }
}
