package vn.vela.tv;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.TimeUnit;
import okhttp3.*;

public final class Updates {
    private final Browser a;
    private final SharedPreferences prefs;
    private boolean busy;
    private volatile Call call;
    private volatile boolean stopped;
    private Release pending;
    /** Found while another screen was open, shown on return. */
    private Release offer;
    private boolean retried;
    private static final OkHttpClient NET=Guest.HTTP.newBuilder().callTimeout(5,TimeUnit.MINUTES).build();
    Updates(Browser b){a=b;prefs=b.getSharedPreferences("updates",0);}
    private String repo(){return prefs.getString("repo",Release.DEFAULT);}
    private String version(){
        try{return a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;}
        catch(Exception e){return "0.0";}
    }
    void configure(){
        EditText box=new EditText(a);box.setSingleLine();box.setHint("https://github.com/ten/kho");
        box.setText(repo());box.selectAll();
        new AlertDialog.Builder(a).setTitle("Kho phát hành GitHub").setView(box)
            .setMessage("Nhập tên/kho công khai của bạn. Chỉ tải APK sau khi bạn chọn cập nhật.")
            .setNegativeButton("Hủy",null).setNeutralButton("Ngắt kết nối",(d,i)->{
                prefs.edit().putString("repo","").remove("last").apply();pending=null;
            }).setPositiveButton("Lưu",(d,i)->{
                String name=Release.repo(box.getText().toString());
                if(name==null){say("Địa chỉ GitHub không hợp lệ");return;}
                pending=null;prefs.edit().putString("repo",name).remove("last").apply();say("Đã lưu. Chọn Cập nhật để kiểm tra.");
            }).show();
    }
    boolean automatic(){return prefs.getBoolean("auto",true);}
    void toggle(){prefs.edit().putBoolean("auto",!automatic()).apply();say(automatic()?"Vela sẽ tự báo khi có bản mới":"Đã tắt tự kiểm tra");}
    /** Quiet check, at most once every two hours. A failed check (TV just woke, Wi-Fi not ready) is tried again soon. */
    private void auto(){
        long now=System.currentTimeMillis(),last=prefs.getLong("last",0);
        if(!automatic()||repo().isEmpty()||busy)return;
        if(last<=now&&now-last<2*3600000L)return;
        check(true);
    }
    void say(String s){Quick.say(a,s);}
    void resume(){
        if(pending!=null){
            Release r=pending;pending=null;
            if(a.getPackageManager().canRequestPackageInstalls())download(r);else say("Chưa được phép cài bản cập nhật");
            return;
        }
        if(offer!=null&&!busy){Release r=offer;offer=null;ask(r,repo());return;}
        auto();
    }
    void destroy(){stopped=true;if(call!=null)call.cancel();}
    private Response request(String url)throws IOException{
        Call c=NET.newCall(new Request.Builder().url(url).header("User-Agent","VelaTV/"+version()).build());
        call=c;if(stopped)throw new IOException();
        return c.execute();
    }
    void check(){check(false);}
    private void check(boolean quiet){
        if(repo().isEmpty()){configure();return;}
        if(busy){say("Đang kiểm tra hoặc tải bản mới");return;}
        busy=true;String source=repo();String current=version();
        if(!quiet)say("Đang kiểm tra GitHub…");
        new Thread(()->{
            Release found=null;String message="Đang dùng bản mới nhất";boolean answered=false;
            try(Response res=request("https://api.github.com/repos/"+source+"/releases/latest")){
                answered=res.isSuccessful()||res.code()==404;
                if(res.code()==404)message="Chưa có bản phát hành công khai hoặc sai tên kho";
                else if(!res.isSuccessful())message="GitHub trả về HTTP "+res.code();
                else{
                    ResponseBody b=res.peekBody(512*1024);
                    Release r=Release.from(source,b.string(),Build.SUPPORTED_ABIS[0]);
                    if(Release.rank(r.version)>Release.rank(current))found=r;
                }
            }catch(IOException ex){message="Không kết nối được GitHub";}
            catch(Exception ex){message="Bản phát hành thiếu APK phù hợp hoặc mã SHA-256";}
            Release r=found;String msg=message;boolean done=answered;
            a.runOnUiThread(()->{
                busy=false;if(stopped||a.isFinishing()||!repo().equals(source))return;
                if(done)prefs.edit().putLong("last",System.currentTimeMillis()).apply();
                else if(quiet&&!retried){retried=true;new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->{if(!stopped&&foreground)auto();},45000);}
                if(r==null){if(!quiet)say(msg);return;}
                if(foreground)ask(r,source);else offer=r;
            });
        },"VelaRelease").start();
    }
    private void ask(Release r,String source){
        AlertDialog d=new AlertDialog.Builder(a).setTitle("Có bản mới  ·  Vela TV "+r.version+"  ·  "+(r.size/1048576)+" MiB")
            .setMessage("Cập nhật ngay trên TV, không cần tải tệp hay gỡ bản cũ. Lịch sử, ghim và danh sách kênh được giữ nguyên. Khi xong, mở lại Vela TV.")
            .setPositiveButton("Cập nhật",(x,i)->{if(repo().equals(source))allow(r);}).setNegativeButton("Để sau",null).show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).requestFocus();
    }
    private void allow(Release r){
        if(a.getPackageManager().canRequestPackageInstalls()){download(r);return;}
        pending=r;
        try{a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())));}
        catch(Exception e){pending=null;say("Mở cài đặt Android và cho phép Vela TV cài ứng dụng");}
    }
    private void download(Release r){
        if(busy)return;
        busy=true;
        ProgressDialog dialog=new ProgressDialog(a);dialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        dialog.setTitle("Đang tải Vela TV "+r.version);dialog.setMax(100);dialog.setCancelable(true);
        java.util.concurrent.atomic.AtomicBoolean cancel=new java.util.concurrent.atomic.AtomicBoolean();
        dialog.setOnCancelListener(d->{cancel.set(true);if(call!=null)call.cancel();});dialog.show();
        new Thread(()->{
            String error=null;File apk=null;
            try{
                File[] left=a.getCacheDir().listFiles((dir,name)->name.startsWith("vela")&&name.endsWith(".apk"));
                if(left!=null)for(File f:left)f.delete();
                apk=File.createTempFile("vela",".apk",a.getCacheDir());
                MessageDigest hash=MessageDigest.getInstance("SHA-256");
                try(Response res=request(r.url);FileOutputStream out=new FileOutputStream(apk)){
                    if(!res.isSuccessful()||!res.request().url().isHttps())throw new IOException();
                    InputStream in=res.body().byteStream();long count=0;int last=-1,n;byte[] buf=new byte[65536];
                    while((n=in.read(buf))!=-1){
                        count+=n;if(count>r.size||cancel.get()||stopped)throw new IOException();
                        hash.update(buf,0,n);out.write(buf,0,n);
                        int pct=(int)(100*count/r.size);if(pct!=last){last=pct;a.runOnUiThread(()->dialog.setProgress(pct));}
                    }
                    if(count!=r.size)throw new IOException();
                }
                StringBuilder digest=new StringBuilder("sha256:");
                for(byte x:hash.digest())digest.append(String.format(Locale.ROOT,"%02x",x&255));
                if(!r.digest.equals(digest.toString()))throw new SecurityException();
                PackageManager pm=a.getPackageManager();
                PackageInfo old=pm.getPackageInfo(a.getPackageName(),PackageManager.GET_SIGNATURES);
                PackageInfo update=pm.getPackageArchiveInfo(apk.getAbsolutePath(),PackageManager.GET_SIGNATURES);
                if(update==null||!old.packageName.equals(update.packageName)||update.versionCode<=old.versionCode||
                    !r.version.equals(update.versionName)||old.signatures==null||old.signatures.length==0||
                    !Arrays.equals(old.signatures,update.signatures))throw new SecurityException();
                if(cancel.get()||stopped||!foreground)throw new IOException();
                install(apk,r.size,cancel);
            }catch(SecurityException e){error="Đã dừng. Sai chữ ký, phiên bản hoặc dữ liệu APK.";}
            catch(Exception e){error="Không thể cập nhật. Kiểm tra mạng, quyền cài và dung lượng trống.";}
            finally{if(apk!=null)apk.delete();}
            String msg=error;a.runOnUiThread(()->{busy=false;if(stopped)return;dialog.dismiss();if(msg!=null&&!cancel.get())say(msg);});
        },"VelaUpdate").start();
    }
    private void install(File f,long size,java.util.concurrent.atomic.AtomicBoolean cancel)throws Exception{
        PackageInstaller pi=a.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(a.getPackageName());
        if(Build.VERSION.SDK_INT>=31)params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);params.setSize(size);
        int id=pi.createSession(params);
        try(PackageInstaller.Session s=pi.openSession(id)){
            try(InputStream in=new FileInputStream(f);OutputStream out=s.openWrite("base.apk",0,size)){
                byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);s.fsync(out);
            }
            if(cancel.get()||stopped||!foreground)throw new IOException();
            PendingIntent cb=PendingIntent.getBroadcast(a,id,new Intent(a,Result.class),
                PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0));
            s.commit(cb.getIntentSender());
        }catch(Exception ex){pi.abandonSession(id);throw ex;}
    }
    static volatile boolean foreground;
    public static final class Result extends BroadcastReceiver {
        public void onReceive(Context c,Intent i){
            int status=i.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
            if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
                Intent next=i.getParcelableExtra(Intent.EXTRA_INTENT);
                if(next!=null&&foreground){
                    try{c.startActivity(next.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return;}catch(Exception ignored){}
                }
                Quick.say(c,"Mở Vela TV và thử cập nhật lại");
            }else if(status!=PackageInstaller.STATUS_SUCCESS)Quick.say(c,"Cập nhật đã hủy hoặc không hoàn tất");
        }
    }
}
