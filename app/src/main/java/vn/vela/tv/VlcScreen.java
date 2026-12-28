package vn.vela.tv;

import android.app.*;
import android.os.*;
import android.os.storage.StorageManager;
import android.view.*;
import android.widget.*;
import org.videolan.libvlc.*;
import org.videolan.libvlc.util.VLCVideoLayout;
import java.util.*;

public final class VlcScreen extends Activity {
    private LibVLC engine;
    private MediaPlayer player;
    private VLCVideoLayout picture;
    private RemoteFile remote;
    private HandlerThread io;
    private ParcelFileDescriptor fd;
    private TextView overlay;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Runnable hide=()->overlay.setVisibility(View.GONE);
    private boolean failed,restored,digital;
    private long pos;
    private boolean ended;
    private final Runnable sleep=()->{if(player!=null){player.pause();picture.setKeepScreenOn(false);banner("Đã tạm dừng theo hẹn giờ");}getIntent().removeExtra("sleepAt");};
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        pos=getIntent().getLongExtra("pos",0);
        FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(0xff000000);setContentView(frame);
        picture=new VLCVideoLayout(this);frame.addView(picture,new FrameLayout.LayoutParams(-1,-1));
        overlay=new TextView(this);overlay.setBackgroundColor(0xd90b0d12);overlay.setTextSize(17);
        overlay.setTextColor(0xffffffff);overlay.setGravity(Gravity.CENTER);overlay.setPadding(18,20,18,20);
        frame.addView(overlay,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
    }
    private void banner(String text){
        overlay.setText(text);overlay.setVisibility(View.VISIBLE);ui.removeCallbacks(hide);ui.postDelayed(hide,5000);
    }
    private void fail(){
        if(failed||isFinishing())return;failed=true;
        String title=getIntent().getStringExtra("historyTitle");
        ErrorLog.add(this,"VLC",(title==null?"":title+": ")+"VLC chưa phát được tệp  "+getIntent().getData());
        new AlertDialog.Builder(this).setTitle("VLC chưa phát được tệp")
            .setMessage("Kiểm tra định dạng, quyền truy cập, phiên đăng nhập và hỗ trợ đọc từng phần của máy chủ.")
            .setPositiveButton("Quay lại",(d,i)->finish()).setOnCancelListener(d->finish()).show();
    }
    @Override public void onStart(){
        super.onStart();Art.playback(true);if(failed)return;
        restored=false;
        long deadline=getIntent().getLongExtra("sleepAt",0);
        if(deadline>0)ui.postDelayed(sleep,Math.max(0,deadline-SystemClock.elapsedRealtime()));
        try{
            engine=new LibVLC(this,Arrays.asList("--network-caching=1800","--file-caching=1200","--no-video-title-show","--no-sub-autodetect-file"));
            player=new MediaPlayer(engine);
            digital=getPreferences(0).getBoolean("digital",false) && player.canDoPassthrough();
            if(digital)player.setAudioDigitalOutputEnabled(true);
            player.attachViews(picture,null,true,false);
            Media m;
            if(getIntent().getBooleanExtra("cloud",false)){
                long size=getIntent().getLongExtra("bytes",0);
                if(size<=0){fail();return;}
                io=new HandlerThread("VelaRead");io.start();
                remote=new RemoteFile(getIntent().getDataString(),size);
                fd=getSystemService(StorageManager.class).openProxyFileDescriptor(ParcelFileDescriptor.MODE_READ_ONLY,remote,new Handler(io.getLooper()));
                m=new Media(engine,fd.getFileDescriptor());
            }else m=new Media(engine,getIntent().getData());
            m.setHWDecoderEnabled(true,false);player.setMedia(m);m.release();
            player.setEventListener(e->{
                if(player==null || isFinishing())return;
                if(e.type==MediaPlayer.Event.EncounteredError)fail();
                if(e.type==MediaPlayer.Event.Playing && !restored){
                    restored=true;if(pos>0 && player.isSeekable())player.setTime(pos);
                    banner("VLC    •    OK phát/dừng    •    ← → tua 10 giây    •    ↑ Tiếng    •    ↓ Phụ đề    •    Menu HDMI");
                }
                if(e.type==MediaPlayer.Event.EndReached){ended=true;finish();}
            });
            player.play();picture.setKeepScreenOn(true);banner("Đang mở bằng VLC…");
        }catch(Exception|LinkageError e){fail();}
    }
    private void tracks(boolean audio){
        MediaPlayer.TrackDescription[] list=audio?player.getAudioTracks():player.getSpuTracks();
        if(list==null || list.length==0){banner(audio?"Không có đường tiếng":"Không có phụ đề nhúng");return;}
        String[] labels=new String[list.length];int current=-1;
        for(int i=0;i<list.length;i++){
            labels[i]=list[i].name;
            if(list[i].id==(audio?player.getAudioTrack():player.getSpuTrack()))current=i;
        }
        new AlertDialog.Builder(this).setTitle(audio?"Đường tiếng":"Phụ đề").setSingleChoiceItems(labels,current,(d,i)->{
            if(player!=null){if(audio)player.setAudioTrack(list[i].id);else player.setSpuTrack(list[i].id);}d.dismiss();
        }).show();
    }
    @Override public boolean onKeyDown(int k,KeyEvent e){
        if(player==null)return super.onKeyDown(k,e);
        switch(k){
            case KeyEvent.KEYCODE_DPAD_CENTER:case KeyEvent.KEYCODE_ENTER:case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if(e.getRepeatCount()==0){if(player.isPlaying()){player.pause();banner("Tạm dừng");}else{player.play();picture.setKeepScreenOn(true);banner("Đang phát");}}return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:case KeyEvent.KEYCODE_DPAD_RIGHT:
                if(player.isSeekable()){
                    long target=Math.max(0,player.getTime()+(k==KeyEvent.KEYCODE_DPAD_LEFT?-10000:10000));
                    player.setTime(target);banner(String.format(Locale.ROOT,"%d:%02d",target/60000,target/1000%60));
                }else banner("Nguồn này chưa hỗ trợ tua");return true;
            case KeyEvent.KEYCODE_MENU:
                if(e.getRepeatCount()!=0)return true;
                if(!player.canDoPassthrough()&&!digital){banner("Thiết bị chưa hỗ trợ chuyển tiếp âm thanh");return true;}
                if(player.setAudioDigitalOutputEnabled(!digital)){
                    digital=!digital;getPreferences(0).edit().putBoolean("digital",digital).apply();
                    banner(digital?"Chuyển tiếp âm thanh HDMI • Bật":"Chuyển tiếp âm thanh HDMI • Tắt");
                }else banner("Chưa đổi được đầu ra âm thanh");
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:tracks(true);return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:tracks(false);return true;
        }
        return super.onKeyDown(k,e);
    }
    @Override public void onStop(){
        ui.removeCallbacks(hide);ui.removeCallbacks(sleep);picture.setKeepScreenOn(false);
        if(remote!=null)remote.cancel();
        if(player!=null){pos=Math.max(0,player.getTime());History.save(this,pos,player.getLength(),ended);player.setEventListener(null);player.stop();player.detachViews();player.release();player=null;}
        if(engine!=null){engine.release();engine=null;}
        if(fd!=null){try{fd.close();}catch(Exception ignored){}fd=null;}
        if(io!=null){io.quitSafely();io=null;}remote=null;HomeRow.sync(this);Art.playback(false);super.onStop();
    }
}
