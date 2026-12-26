package vn.vela.tv;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.SystemClock;
import android.widget.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

final class Quick {
    static SharedPreferences settings(Context c){return c.getSharedPreferences("player",0);}
    static boolean steady(Context c){return settings(c).getBoolean("steady",false);}
    static String mode(Context c){return steady(c)?"Ưu tiên ổn định":"Mở nhanh";}
    static void options(Activity a,Runnable refresh){
        boolean remember=settings(a).getBoolean("remember",true);
        String[] choices={"Mở nhanh   •   Đệm đầu 0,7 giây","Ưu tiên ổn định   •   Đệm đầu 2,8 giây",
            remember?"Tắt ghi nhớ vị trí":"Bật ghi nhớ vị trí","Xóa lịch sử xem"};
        new AlertDialog.Builder(a).setTitle("Phát video  ·  "+mode(a))
            .setItems(choices,(d,i)->{
                if(i<2)settings(a).edit().putBoolean("steady",i==1).apply();
                if(i==2)settings(a).edit().putBoolean("remember",!remember).apply();
                if(i==3)new AlertDialog.Builder(a).setTitle("Xóa lịch sử và vị trí đã lưu?").setPositiveButton("Xóa",(x,y)->{settings(a).edit().remove("history").apply();refresh.run();}).setNegativeButton("Hủy",null).show();
                refresh.run();
            }).show();
    }
    static String clock(long ms){return String.format(Locale.ROOT,"%d:%02d",ms/60000,ms/1000%60);}
    static void say(Context c,String text){Toast.makeText(c,text,Toast.LENGTH_SHORT).show();}
    static void pins(Browser a,String current){
        SharedPreferences p=a.getSharedPreferences("pins",0);
        List<String> list=new ArrayList<>(p.getAll().keySet());
        Collections.sort(list);list.add(0,"＋  Ghim địa chỉ đang nhập");
        if(list.size()>1)list.add("Xóa một mục…");
        new AlertDialog.Builder(a).setTitle("Đã ghim").setItems(list.toArray(new String[0]),(d,i)->{
            if(i==0){
                String raw=current.trim();
                if(!raw.contains("://"))raw="https://"+raw;
                Uri u=Uri.parse(raw);
                if(!"https".equals(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||
                   !u.getHost().contains(".")||raw.contains(" ")||raw.length()>4096||
                   "drive.usercontent.google.com".equals(u.getHost())){
                    say(a,"Nhập tên miền hoặc link chia sẻ HTTPS trước");return;
                }
                String url=raw;
                EditText box=new EditText(a);box.setSingleLine();box.setText(u.getHost());box.selectAll();
                new AlertDialog.Builder(a).setTitle("Đặt tên cho liên kết").setView(box)
                    .setMessage("Địa chỉ đầy đủ sẽ lưu trên TV. Chỉ ghim link bạn muốn chia sẻ với người dùng TV này.")
                    .setPositiveButton("Lưu",(r,t)->{
                        String name=box.getText().toString().trim();
                        if(name.isEmpty()||name.length()>64||p.contains(name)||p.getAll().size()>=12){
                            say(a,"Dùng tên mới, tối đa 64 ký tự và 12 mục");return;}
                        p.edit().putString(name,url).apply();a.shelf.refresh();say(a,"Đã ghim "+name);
                    }).setNegativeButton("Hủy",null).show();
            }else if(i==list.size()-1){
                String[] saved=list.subList(1,list.size()-1).toArray(new String[0]);
                new AlertDialog.Builder(a).setTitle("Chọn mục cần xóa").setItems(saved,(x,y)->{p.edit().remove(saved[y]).apply();a.shelf.refresh();}).show();
            }else a.openPinned(p.getString(list.get(i),""));
        }).show();
    }
}
