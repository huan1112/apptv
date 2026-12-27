package vn.vela.tv;

import android.app.*;
import android.content.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.upstream.*;
import androidx.media3.ui.*;
import java.util.*;

final class Theater extends DefaultRenderersFactory {
    final Cinema a;final SharedPreferences p;final String key;
    volatile int offset;
    volatile long totalBytes,media=-1,network=-1;
    final boolean cinema,steady;
    boolean skipped,ended;
    Theater(Cinema owner,boolean stable){
        super(owner);a=owner;p=Quick.settings(a);steady=stable;
        key=a.getIntent().getStringExtra("series");
        cinema=p.getBoolean("cinema",true);offset=p.getInt("offset",0);
        setEnableDecoderFallback(true);
        setExtensionRendererMode(EXTENSION_RENDERER_MODE_OFF);
    }
    @Override protected void buildTextRenderers(Context c,androidx.media3.exoplayer.text.TextOutput out,android.os.Looper looper,int mode,ArrayList<Renderer> list){
        int start=list.size();super.buildTextRenderers(c,out,looper,mode,list);
        for(int i=start;i<list.size();i++)list.set(i,new ForwardingRenderer(list.get(i)){
            @Override public void render(long time,long now)throws ExoPlaybackException{
                super.render(Math.max(0,time-1000L*offset),now);
            }
        });
    }
    volatile long seekUntil;
    DefaultLoadControl load(int mb,boolean sony){
        return new DefaultLoadControl(new DefaultAllocator(true,65536),steady?8000:5000,30000,steady?2800:700,steady?4500:2500,mb*1048576,false,sony&&mb>=64?10000:mb>=64?6000:mb>=32?3000:0,sony&&mb>=64){
            @Override public boolean shouldContinueLoading(LoadControl.Parameters params){
                int base=Core.window(network,media,steady);
                if(params.bufferedDurationUs>=Core.ahead(base,network,media,android.os.SystemClock.elapsedRealtime()<seekUntil,mb)*1000000L)return false;
                return super.shouldContinueLoading(params);
            }
        };
    }
    void style(){
        SubtitleView v=a.screen.getSubtitleView();if(v==null)return;
        v.setApplyEmbeddedStyles(false);v.setApplyEmbeddedFontSizes(false);
        v.setFractionalTextSize(p.getInt("font",54)/1000f);
        v.setStyle(new CaptionStyleCompat(p.getInt("ink",-1),0x55000000,0,CaptionStyleCompat.EDGE_TYPE_OUTLINE,0xff000000,null));
    }
    void subs(){
        if(a.player==null)return;
        ArrayList<String> names=new ArrayList<>(Arrays.asList("Tắt phụ đề","Tự động","Cỡ chữ","Màu chữ","Độ trễ   "+offset+" ms"));
        List<TrackSelectionOverride> tracks=new ArrayList<>();
        for(Tracks.Group g:a.player.getCurrentTracks().getGroups())if(g.getType()==C.TRACK_TYPE_TEXT)
            for(int i=0;i<g.length;i++)if(g.isTrackSupported(i)){
                Format f=g.getTrackFormat(i);names.add((g.isTrackSelected(i)?"✓  ":"")+(f.label!=null?f.label:f.language!=null?f.language:"Phụ đề "+(tracks.size()+1)));
                tracks.add(new TrackSelectionOverride(g.getMediaTrackGroup(),i));
            }
        new AlertDialog.Builder(a).setTitle("Phụ đề  ·  "+tracks.size()+" đường").setItems(names.toArray(new String[0]),(d,i)->{
            if(a.player==null)return;
            if(i==2||i==3){
                new AlertDialog.Builder(a).setTitle(names.get(i)).setItems(i==2?new String[]{"Nhỏ","Vừa","Lớn","Rất lớn"}:new String[]{"Trắng","Vàng","Xanh ngọc","Cam"},(x,j)->{
                    p.edit().putInt(i==2?"font":"ink",i==2?new int[]{40,54,68,82}[j]:new int[]{-1,0xffffe268,0xff8bffe0,0xffffb85a}[j]).apply();style();
                }).show();
            }else if(i==4){
                new AlertDialog.Builder(a).setTitle("Độ trễ phụ đề").setItems(new String[]{"Sớm 1 giây","Sớm 250 ms","Đặt lại","Muộn 250 ms","Muộn 1 giây"},(x,j)->{
                    offset=j==2?0:Math.max(-10000,Math.min(10000,offset+new int[]{-1000,-250,0,250,1000}[j]));
                    p.edit().putInt("offset",offset).apply();Quick.say(a,"Phụ đề  "+offset+" ms");
                }).show();
            }else{
                TrackSelectionParameters.Builder t=a.player.getTrackSelectionParameters().buildUpon().clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT,i==0);
                if(i>=5)t.setOverrideForType(tracks.get(i-5));a.player.setTrackSelectionParameters(t.build());
            }
        }).show();
    }
    int skip(String part){return key==null?0:p.getInt(part+key,0);}
    void options(){
        boolean auto=p.getBoolean("autoNext",true);
        new AlertDialog.Builder(a).setTitle("Cinema và phát liên tục").setItems(new String[]{
            (p.getBoolean("cinema",true)?"✓  ":"")+"Cinema · Khớp tần số quét khi hỗ trợ",
            (auto?"✓  ":"")+"Tự phát tập sau","Bỏ đầu phim  ·  "+skip("intro")+" giây",
            "Bỏ cuối phim  ·  "+skip("outro")+" giây","Phát tập sau ngay"},(d,i)->{
            if(i==0){p.edit().putBoolean("cinema",!p.getBoolean("cinema",true)).apply();Quick.say(a,"Áp dụng từ lần mở video sau");}
            if(i==1){p.edit().putBoolean("autoNext",!auto).apply();Quick.say(a,auto?"Tắt tự phát":"Bật tự phát");}
            if(i==2||i==3){
                if(key==null){Quick.say(a,"Mở phim từ thư mục bộ phim để lưu thiết lập");return;}
                new AlertDialog.Builder(a).setTitle("Áp dụng cho thư mục này").setItems(new String[]{"Không bỏ","15 giây","30 giây","60 giây","85 giây","90 giây","120 giây","150 giây"},(z,j)->{
                    p.edit().putInt((i==2?"intro":"outro")+key,new int[]{0,15,30,60,85,90,120,150}[j]).apply();a.refreshSkip();
                }).show();
            }
            if(i==4&&!next())Quick.say(a,"Chưa tìm thấy tập kế tiếp cùng thư mục");
        }).show();
    }
    boolean next(){
        Intent src=a.getIntent();if(!src.hasExtra("next")||a.isFinishing())return false;
        a.setResult(Activity.RESULT_FIRST_USER+1,new Intent().putExtra("next",src.getStringExtra("next")).putExtra("nextName",src.getStringExtra("nextName")));
        a.finish();return true;
    }
    void finishEpisode(){
        if(ended||a.isFinishing())return;
        ended=true;a.save(true);
        if(p.getBoolean("autoNext",true)&&a.getIntent().hasExtra("next")&&a.deadline==0)countdown();
    }
    private AlertDialog timer;
    private android.os.CountDownTimer clock;
    void cancelCountdown(){
        if(clock!=null){clock.cancel();clock=null;}
        if(timer!=null){timer.dismiss();timer=null;}
    }
    private void countdown(){
        cancelCountdown();
        timer=new AlertDialog.Builder(a).setTitle("Tập tiếp theo").setMessage(a.getIntent().getStringExtra("nextName"))
            .setPositiveButton("Phát ngay",(d,i)->next()).setNegativeButton("Dừng",null)
            .setOnDismissListener(d->{if(clock!=null)clock.cancel();}).show();
        clock=new android.os.CountDownTimer(10000,1000){
            public void onTick(long ms){if(timer!=null)timer.setTitle("Tập tiếp theo  ·  "+((ms+999)/1000)+" giây");}
            public void onFinish(){if(timer!=null&&timer.isShowing()&&!a.isFinishing()){timer.dismiss();next();}}
        }.start();
    }
    boolean estimated;
    void measure(){
        if(a.player==null)return;
        Format f=a.player.getVideoFormat();
        int known=f==null?-1:f.bitrate;
        media=Tuning.bitrate(known,totalBytes>0?totalBytes:a.getIntent().getLongExtra("bytes",0),a.player.getDuration());
        estimated=known<=0&&media>0;
    }
    void tick(){
        if(a.player==null||a.isFinishing())return;
        measure();
        long duration=a.player.getDuration(),pos=a.player.getCurrentPosition();
        if(a.player.isPlaying()&&duration>0&&a.player.isCurrentMediaItemSeekable()){
            int in=skip("intro"),out=skip("outro");
            if(!skipped){
                skipped=true;
                if(in>0&&pos<1500&&duration>(in+out+5)*1000L)a.player.seekTo(in*1000L);
            }
            if(out>0&&duration>(in+out+5)*1000L&&pos>=duration-out*1000L&&!ended){
                a.player.pause();finishEpisode();
            }
        }
    }
    String rate(long bits){return bits<=0?"—":String.format(Locale.US,"%.1f Mbps",bits/1000000.0);}
}
