package vn.vela.tv;

import android.app.*;
import android.content.*;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.widget.*;
import java.util.*;
import org.json.JSONArray;

/** Every setting lives here, in a few short groups that a remote can walk through. */
final class Menus {
    private static void list(Browser b,String title,String[] labels,java.util.function.IntConsumer pick){
        new AlertDialog.Builder(b).setTitle(title).setItems(labels,(d,i)->pick.accept(i))
            .setNegativeButton("Đóng",null).show();
    }
    static void films(Browser b){
        list(b,"Kho phim",new String[]{"▤  Thư mục Drive","✦  Mới phát hiện","4K / UHD","HDR","Remux","✓  Đã xem"},i->{
            if(i==0)b.index.list(false);else b.index.collection(i-1);
        });
    }
    static void settings(Browser b){
        list(b,"Cài đặt  ·  Vela "+Guest.version(b)+(BuildConfig.LITE?"  Lite":""),
            new String[]{"Phát video","Kho phim","Truyền hình","Điện thoại và sao lưu","Trình duyệt","Kho cập nhật GitHub"},i->{
            if(i==0)playback(b);
            if(i==1)library(b);
            if(i==2)television(b);
            if(i==3)phone(b);
            if(i==4)browser(b);
            if(i==5)b.configureUpdates();
        });
    }
    private static boolean on(Context c,String key,boolean fallback){return Quick.settings(c).getBoolean(key,fallback);}
    private static String mark(Context c,String key,boolean fallback,String label){return (on(c,key,fallback)?"✓  ":"○  ")+label;}
    private static void flip(Context c,String key,boolean fallback){Quick.settings(c).edit().putBoolean(key,!on(c,key,fallback)).apply();}
    private static void playback(Browser b){
        boolean steady=Quick.steady(b);
        list(b,"Phát video",new String[]{
            (steady?"○  ":"✓  ")+"Mở nhanh",(steady?"✓  ":"○  ")+"Ưu tiên ổn định",
            mark(b,"remember",true,"Ghi nhớ chỗ đang xem"),mark(b,"choose",true,"Hỏi xem tiếp hoặc từ đầu"),
            mark(b,"strict",false,"Chỉ bản gốc Drive"),mark(b,"reclaim",false,"Đóng trang web khi mở phim Drive"),
            "Xóa lịch sử xem"},i->{
            if(i<2)Quick.settings(b).edit().putBoolean("steady",i==1).apply();
            if(i==2)flip(b,"remember",true);
            if(i==3)flip(b,"choose",true);
            if(i==4)flip(b,"strict",false);
            if(i==5)flip(b,"reclaim",false);
            if(i==6){
                new AlertDialog.Builder(b).setTitle("Xóa lịch sử và vị trí đã lưu?")
                    .setPositiveButton("Xóa",(d,w)->{Quick.settings(b).edit().remove("history").apply();b.updateHome();})
                    .setNegativeButton("Hủy",null).show();return;
            }
            b.updateHome();playback(b);
        });
    }
    private static void library(Browser b){
        list(b,"Kho phim",new String[]{mark(b,"discover",false,"Tìm phim mới khi mở app (6 giờ)"),mark(b,"group",true,"Gộp các bản phim cùng tên"),
            "Quét kho phim ngay","Khóa TMDB (dùng trong phiên)","Tệp NAS · SMB / WebDAV"},i->{
            if(i==0){flip(b,"discover",false);library(b);}
            if(i==1){flip(b,"group",true);library(b);}
            if(i==2)b.index.scan(true);
            if(i==3)Studio.tmdbKey(b);
            if(i==4)Studio.nas(b);
        });
    }
    private static void television(Browser b){
        list(b,"Truyền hình",new String[]{mark(b,"startTV",false,"Mở kênh gần nhất khi vào app"),"Cập nhật danh sách kênh"},i->{
            if(i==0){flip(b,"startTV",false);television(b);}
            if(i==1)b.startActivity(new Intent(b,LiveTV.class).putExtra("refreshFree",true));
        });
    }
    private static void phone(Browser b){
        list(b,"Điện thoại và sao lưu",new String[]{"Gửi link, điều khiển hoặc đồng bộ bằng điện thoại","Sao lưu và khôi phục qua điện thoại"},i->{
            if(i==0)Bridge.menu(b);
            if(i==1)Bridge.backup(b);
        });
    }
    private static void browser(Browser b){
        list(b,"Trình duyệt",new String[]{"Công cụ tìm kiếm  •  "+b.engineName(),"Xóa cookie, lịch sử và bộ nhớ web"},i->{
            if(i==0)b.chooseEngine();
            if(i==1)new AlertDialog.Builder(b).setTitle("Xóa cookie, lịch sử và bộ nhớ web?").setPositiveButton("Xóa",(d,w)->b.clearWebData())
                .setNegativeButton("Hủy",null).show();
        });
    }
    static void errors(Browser b){
        List<JSONArray> rows=ErrorLog.read(b);
        String title="Báo lỗi  ·  Vela "+Guest.version(b)+"  ·  "+android.os.Build.MODEL+"  ·  Android "+android.os.Build.VERSION.RELEASE;
        AlertDialog.Builder dialog=new AlertDialog.Builder(b).setTitle(title).setNegativeButton("Đóng",null);
        if(rows.isEmpty()){dialog.setMessage("Chưa ghi nhận lỗi nào. Khi phim hoặc kênh không phát được, mở lại màn này rồi chụp ảnh.").show();return;}
        java.text.DateFormat time=new java.text.SimpleDateFormat("dd/MM HH:mm",Locale.ROOT);
        String[] labels=new String[rows.size()];
        for(int i=0;i<labels.length;i++){
            JSONArray row=rows.get(i);
            labels[i]=time.format(new Date(row.optLong(0)))+"  ·  "+row.optString(2)+"  ·  bản "+row.optString(1)+"\n"+row.optString(3);
        }
        // Plain rows may wrap over several lines, so a photo shows the whole reason.
        ArrayAdapter<String> adapter=new ArrayAdapter<>(b,android.R.layout.simple_list_item_1,labels);
        dialog.setAdapter(adapter,(d,i)->new AlertDialog.Builder(b).setMessage(labels[i]).setPositiveButton("Đóng",(x,w)->errors(b)).show())
            .setNeutralButton("Xóa hết",(d,w)->{ErrorLog.clear(b);Quick.say(b,"Đã xóa nhật ký lỗi");}).show();
    }
}
