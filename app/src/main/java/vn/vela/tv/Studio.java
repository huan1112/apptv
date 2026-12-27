package vn.vela.tv;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.widget.*;
import java.util.*;
import okhttp3.*;
import org.json.*;

final class Studio {
    static void shortcuts(Browser b,LinearLayout body){
        HorizontalScrollView strip=new HorizontalScrollView(b);
        strip.setHorizontalScrollBarEnabled(false);
        LinearLayout row=new LinearLayout(b);strip.addView(row);body.addView(strip);
        Ui.open(strip,row);
        row.setPadding(Ui.dp(b,18),Ui.dp(b,8),0,Ui.dp(b,6));
        String[] labels={"✦  Mới phát hiện","4K / UHD","HDR","Remux","✓  Đã xem","NAS","Cài đặt"};
        for(int i=0;i<labels.length;i++){
            int at=i;
            Button v=new Button(b);Ui.card(v,Ui.PANEL,i==1?Ui.GOLD:Ui.TEXT);
            v.setText(labels[i]);v.setTextSize(15);v.setAllCaps(false);
            v.setOnClickListener(x->{if(at<5)b.index.collection(at);else if(at==5)nas(b);else menu(b);});
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,Ui.dp(b,48));p.rightMargin=Ui.dp(b,8);row.addView(v,p);
        }
    }
    static String token="";
    static void menu(Browser b){
        SharedPreferences p=Quick.settings(b);
        String[] keys={"strict","discover","startTV","group","reclaim","choose"};
        String[] labels={"Chỉ bản gốc Drive","Tìm phim mới khi mở app (6 giờ)","Mở kênh gần nhất khi vào app","Gộp các bản phim cùng tên","Đóng trang web khi mở phim Drive","Hỏi xem tiếp hoặc từ đầu","Quét kho phim ngay","Tệp NAS · SMB / WebDAV","TMDB · Khóa đọc trong phiên","Cập nhật danh sách TV"};
        for(int i=0;i<keys.length;i++)labels[i]=(p.getBoolean(keys[i],i==3||i==5)?"✓  ":"○  ")+labels[i];
        new AlertDialog.Builder(b).setTitle("Vela 1.6  ·  "+(BuildConfig.LITE?"Lite":"Đầy đủ"))
            .setItems(labels,(d,i)->{
                if(i<keys.length){p.edit().putBoolean(keys[i],!p.getBoolean(keys[i],i==3||i==5)).apply();menu(b);}
                else if(i==6)b.index.scan(true);
                else if(i==7)nas(b);
                else if(i==8){
                    EditText input=new EditText(b);input.setSingleLine();input.setInputType(129);
                    new AlertDialog.Builder(b).setTitle("TMDB · API Read Access Token").setView(input)
                    .setMessage("Tên phim chỉ được gửi tới TMDB khi chọn tra cứu. Để trống để xóa khóa. This product uses the TMDB API but is not endorsed or certified by TMDB.")
                    .setPositiveButton("Lưu",(x,j)->token=input.getText().toString().trim()).setNegativeButton("Hủy",null).show();
                }else b.startActivity(new Intent(b,LiveTV.class).putExtra("refreshFree",true));
            }).show();
    }
    static void nas(Browser b){
        EditText input=new EditText(b);input.setSingleLine();
        input.setHint("https://máy-chủ/phim.mkv hoặc smb://192.168.1.2/share/phim.mkv");
        new AlertDialog.Builder(b).setTitle("Mở tệp trực tiếp trên NAS")
            .setMessage("WebDAV qua HTTPS hoặc SMB khách trên mạng riêng (bản đầy đủ). Không nhập mật khẩu trong URL.")
            .setView(input).setPositiveButton("Phát",(d,i)->{
                String raw=input.getText().toString().trim();
                try{
                    java.net.URI u=new java.net.URI(raw);
                    if(u.getHost()==null||u.getUserInfo()!=null||u.getPath().length()<2)throw new Exception();
                    if("https".equals(u.getScheme())){b.play(raw,raw);return;}
                    if("smb".equals(u.getScheme())&&!BuildConfig.LITE&&u.getHost().matches("(?:10\\.|192\\.168\\.|172\\.(?:1[6-9]|2\\d|3[01])\\.)[0-9.]+")&&java.net.InetAddress.getByName(u.getHost()).isSiteLocalAddress()){
                        b.startActivity(new Intent(b,VlcScreen.class).setData(Uri.parse(raw)));return;
                    }
                }catch(Exception ignored){}
                Quick.say(b,"Kiểm tra địa chỉ tệp hoặc cài bản đầy đủ cho SMB");
            }).setNegativeButton("Hủy",null).show();
    }
    static void details(Browser b,PublicDrive f,Runnable changed){
        Smart info=Smart.of(f.title);
        String link=f.page();
        String[] entries={"★  Thêm / bỏ yêu thích","✓  Đánh dấu đã xem","Tra cứu phim trên TMDB","Mở bản gốc bằng Google","Kiểm tra tệp & khả năng tua","Quên nguồn ưu tiên"};
        new AlertDialog.Builder(b).setTitle(info.badge()+f.title).setItems(entries,(d,i)->{
            if(i==0)Lounge.favorite(b,link,f.title);
            if(i==1){
                if(!Quick.settings(b).getBoolean("remember",true)){Quick.say(b,"Hãy bật lịch sử xem");return;}
                List<History.Entry> h=History.read(b);History.update(h,new History.Entry(link,f.title,0,0));History.write(b,h);
            }
            if(i==2)lookup(b,info.movie());
            if(i==3)b.guest().account(f,-1);
            if(i==4)probe(b,f);
            if(i==5)Quick.settings(b).edit().remove("oauth."+f.id).apply();
            if(i<2){changed.run();b.updateHome();}
        }).show();
    }
    static void probe(Browser b,PublicDrive f){
        Quick.say(b,"Đang kiểm tra phản hồi Drive…");
        new Thread(()->{
            String result;
            try(Response r=Guest.HTTP.newCall(new Request.Builder().url(f.download()).header("Range","bytes=0-").header("Accept-Encoding","identity").build()).execute()){
                String type=r.header("Content-Type","");
                result="HTTP "+r.code()+" · "+type+"\n"+(type.contains("html")?"Drive cần xác nhận hoặc yêu cầu quyền.":r.code()==206&&r.header("Content-Range")!=null?"Máy chủ hỗ trợ đọc từng đoạn. Khả năng tua còn phụ thuộc định dạng.":"Chưa xác nhận được hỗ trợ tua.");
            }catch(Exception e){result="Kiểm tra kết nối mạng";}
            String msg=result;
            b.runOnUiThread(()->{if(!b.isDestroyed()&&!b.isFinishing())new AlertDialog.Builder(b).setTitle(f.title).setMessage(msg+"\nBấm INFO khi phát để xem codec, HDR và âm thanh thực tế.").setPositiveButton("Đóng",null).show();});
        },"DriveCheck").start();
    }
    private static final OkHttpClient TM=Guest.HTTP.newBuilder().followRedirects(false).build();
    static JSONObject api(String path,String secret)throws Exception{
        try(Response r=TM.newCall(new Request.Builder().url("https://api.themoviedb.org/3/"+path)
                .header("Authorization","Bearer "+secret).build()).execute()){
            if(!r.isSuccessful())throw new java.io.IOException();
            return new JSONObject(Guest.text(r,2*1024*1024));
        }
    }
    static void lookup(Browser b,String title){
        String secret=token;
        if(secret.isEmpty()){Quick.say(b,"Thêm khóa TMDB trong Cài đặt");return;}
        Quick.say(b,"Đang tìm trên TMDB…");
        new Thread(()->{
            try{
                JSONObject first=api("search/movie?language=vi-VN&query="+Uri.encode(title),secret).getJSONArray("results").getJSONObject(0);
                JSONObject movie=api("movie/"+first.getInt("id")+"?language=vi-VN&append_to_response=credits",secret);
                JSONArray actors=movie.getJSONObject("credits").getJSONArray("cast");
                List<String> names=new ArrayList<>();
                for(int i=0;i<Math.min(5,actors.length());i++)names.add(actors.getJSONObject(i).optString("name"));
                b.runOnUiThread(()->{
                    if(b.isFinishing()||b.isDestroyed())return;
                    ImageView pic=new ImageView(b);pic.setAdjustViewBounds(true);pic.setMaxHeight(Ui.dp(b,180));
                    String poster=movie.optString("poster_path","");
                    if(poster.matches("/[a-zA-Z0-9._-]+"))Art.into(pic,"https://image.tmdb.org/t/p/w342"+poster,342);
                    new AlertDialog.Builder(b).setTitle(movie.optString("title")+" · "+movie.optString("release_date")+"  ★ "+movie.optString("vote_average"))
                        .setMessage(movie.optString("overview")+"\n\n"+String.join(", ",names)+"\nTMDB").setView(pic).setPositiveButton("Đóng",null).show();
                });
            }catch(Exception e){b.runOnUiThread(()->Quick.say(b,"Không có kết quả. Kiểm tra khóa TMDB và mạng."));}
        },"VelaTMDB").start();
    }
}
