package vn.vela.tv;

import android.app.*;
import android.os.Bundle;
import android.content.Intent;
import android.view.*;
import androidx.media3.common.*;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;
import okhttp3.*;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

@UnstableApi
public final class Cinema extends Activity {
    private static final String HTML="HTML page instead of media: ";
    private static final OkHttpClient HTTP=Guest.HTTP.newBuilder()
        .followSslRedirects(false)
        .connectTimeout(12,TimeUnit.SECONDS).readTimeout(25,TimeUnit.SECONDS)
        .addInterceptor(chain->{
            Response response=chain.proceed(chain.request());
            String type=response.header("Content-Type","");
            if(response.isSuccessful() && type.regionMatches(true,0,"text/html",0,9)){
                String why="";
                try{
                    String html=response.peekBody(65536).string();
                    why=PublicDrive.pageTitle(html);
                    if("drive.usercontent.google.com".equals(response.request().url().host())){
                        String reason=Signal.refusal(org.jsoup.Jsoup.parse(html).body().text());
                        if(reason!=null&&!reason.contains("chưa xác định"))why="DRIVE "+reason;
                    }
                }catch(IOException ignored){}
                response.close();throw new IOException(HTML+why);
            }
            return response;
        }).build();
    private DriveSource.Pool pool;
    private DriveMedia original;
    private volatile String transfer="";
    private TvProfile profile;
    private void releaseReaders(){
        if(pool!=null){pool.dispose();pool=null;}
    }
    private String audioLabel(Format f){
        if(f==null)return "Chưa đọc được đường tiếng";
        return Signal.sound(f.sampleMimeType,f.channelCount)+(f.language!=null?"  ·  "+f.language:"");
    }
    private void soundMenu(){
        if(player==null)return;
        java.util.List<TrackSelectionOverride> options=new java.util.ArrayList<>();
        java.util.List<String> labels=new java.util.ArrayList<>();
        labels.add("Tự động theo thiết bị");
        for(Tracks.Group group:player.getCurrentTracks().getGroups()){
            if(group.getType()!=C.TRACK_TYPE_AUDIO)continue;
            for(int j=0;j<group.length;j++){
                if(!group.isTrackSupported(j))continue;
                Format f=group.getTrackFormat(j);
                options.add(new TrackSelectionOverride(group.getMediaTrackGroup(),j));
                labels.add((group.isTrackSelected(j)?"✓  ":"")+audioLabel(f)+(f.label==null?"":"  ·  "+f.label));
            }
        }
        new AlertDialog.Builder(this).setTitle("Đường tiếng của phim").setItems(labels.toArray(new String[0]),(d,i)->{
            if(player==null)return;
            TrackSelectionParameters.Builder b=player.getTrackSelectionParameters().buildUpon().clearOverridesOfType(C.TRACK_TYPE_AUDIO);
            if(i>0)b.setOverrideForType(options.get(i-1));
            player.setTrackSelectionParameters(b.build());
        }).show();
    }
    private String diagnostics(){
        if(player==null)return "";
        theater.measure();
        Format f=player.getVideoFormat();
        String video=f==null?"Đang đọc video":f.width+" × "+f.height+"  ·  "+(f.frameRate>0?Math.round(f.frameRate)+" fps  ·  ":"")+
            Signal.picture(f.sampleMimeType,f.codecs,f.colorInfo==null?-1:f.colorInfo.colorTransfer);
        String drop=player.getVideoDecoderCounters()==null?"":"  ·  Bỏ "+player.getVideoDecoderCounters().droppedBufferCount+" khung";
        String body=video+"\nMạng  "+theater.rate(theater.network)+"    ·    Nguồn  "+(theater.estimated?"≈ ":"")+theater.rate(theater.media)+"\n"+audioLabel(player.getAudioFormat())+"\nĐệm "+player.getTotalBufferedDuration()/1000+" giây  ·  "+profile.targetMb+" MiB"+drop+
            "\nKhung đầu "+(firstFrame==0?"đang chờ":firstFrame+" ms")+"  ·  "+Quick.mode(this)+"\nĐịnh dạng nguồn có thể khác tín hiệu TV và loa nhận được.";
        if(!player.isCurrentMediaItemLive())body+="\nVị trí  "+Quick.clock(player.getCurrentPosition())+
            "  ·  Mở từ  "+Quick.clock(getIntent().getLongExtra("startAt",0));
        String seek=player.isCurrentMediaItemSeekable()?"Có thể tua":"Chưa thể tua";
        String health=theater.media<=0||theater.network<=0?"Đang đo":theater.network<theater.media?"Mạng chậm hơn phim":player.getTotalBufferedDuration()<1500?"Đệm thấp":"Đủ băng thông ước tính";
        if(HayFeed.saved(getIntent().getStringExtra("historyLink"))!=null){
            body+="\nNguồn phát  ·  "+getIntent().getData().getHost()+"   ·   HLS";
            if(mediaHost!=null)body+="\nMáy chủ đoạn phim  ·  "+mediaHost;
        }
        if(!transfer.isEmpty())body+="\n"+transfer;
        return body+"\n"+seek+"  ·  "+health+"\nTua gần nhất  "+(seekMs<0?"—":seekMs+" ms")+"   ·   Nối lại "+retries+" lần";
    }
    private volatile String mediaHost;
    private long seekStart,seekMs=-1;
    private Dialog info;
    private void stats(){
        if(player==null||info!=null)return;
        Dialog d=Sheet.show(this,"Thông tin nguồn  ·  "+profile.label,diagnostics(),new String[]{"Đường tiếng","Đóng"},this::soundMenu,()->{});
        info=d;
        Runnable tick=new Runnable(){public void run(){
            if(!d.isShowing()||player==null)return;
            android.widget.TextView t=d.findViewById(android.R.id.message);
            if(t!=null)t.setText(diagnostics());
            handler.postDelayed(this,1000);
        }};
        handler.postDelayed(tick,1000);
        d.setOnDismissListener(x->{handler.removeCallbacks(tick);info=null;});
    }
    PlayerView screen;
    ExoPlayer player;
    Theater theater;
    int retries;
    private final Runnable resetRetries=()->retries=0;
    private final Runnable pulse=new Runnable(){public void run(){
        if(player!=null&&player.isPlaying()){
            theater.tick();
            if(theater.skip("outro")>0&&player.isPlaying())handler.postDelayed(this,750);
        }
    }};
    void refreshSkip(){handler.removeCallbacks(pulse);if(player!=null&&player.isPlaying())handler.post(pulse);}
    private long position;
    private boolean resume=true, switching;
    long deadline;
    private long opened;
    private long firstFrame;
    private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable sleep=()->{
        if(player!=null){player.pause();screen.setKeepScreenOn(false);Quick.say(this,"Đã tạm dừng theo hẹn giờ");}
        deadline=0;
    };
    private final Runnable checkpoint=new Runnable(){
        public void run(){
            if(player!=null && player.isPlaying())save(false);
            handler.postDelayed(this,20000);
        }
    };
    void save(boolean ended){
        if(theater!=null&&theater.ended)ended=true;
        if(player!=null && firstFrame>0 && !player.isCurrentMediaItemLive())History.save(this,player.getCurrentPosition(),player.getDuration(),ended);
    }
    private void controls(){
        if(player==null)return;
        String timer=deadline==0?"Hẹn giờ dừng":"Hẹn giờ  •  Còn "+Quick.clock(Math.max(0,deadline-android.os.SystemClock.elapsedRealtime()));
        new AlertDialog.Builder(this).setTitle("Điều khiển video")
            .setItems(new String[]{"Tốc độ  •  "+player.getPlaybackParameters().speed+"×",timer,"Xem từ đầu","Bỏ qua 85 giây","Thông tin phát","Chuyển sang VLC","Đường tiếng","Phụ đề và độ trễ","Cinema và tập tiếp theo",Lounge.has(this,getIntent().getStringExtra("historyLink"))?"Bỏ phim yêu thích":"★ Thêm phim yêu thích"},(d,i)->{
                if(player==null)return;
                if(i==0)new AlertDialog.Builder(this).setTitle("Tốc độ phát").setItems(new String[]{"0,75×","1×","1,25×","1,5×","1,75×","2×"},(x,j)->{
                    if(player!=null)player.setPlaybackSpeed(new float[]{0.75f,1f,1.25f,1.5f,1.75f,2f}[j]);
                }).show();
                if(i==1)new AlertDialog.Builder(this).setTitle("Tự tạm dừng").setItems(new String[]{"Tắt","15 phút","30 phút","45 phút","60 phút","90 phút"},(x,j)->{
                    long delay=new int[]{0,15,30,45,60,90}[j]*60000L;
                    handler.removeCallbacks(sleep);deadline=0;
                    if(delay>0){deadline=android.os.SystemClock.elapsedRealtime()+delay;handler.postDelayed(sleep,delay);}
                    Quick.say(this,delay>0?"Dừng sau "+delay/60000+" phút":"Đã tắt hẹn giờ");
                }).show();
                if(i==2||i==3){
                    if(!player.isCurrentMediaItemSeekable()){Quick.say(this,"Nguồn này chưa cho phép tua");return;}
                    long target=i==2?0:player.getCurrentPosition()+85000;
                    if(player.getDuration()>0)target=Math.min(target,Math.max(0,player.getDuration()-1000));
                    player.seekTo(target);player.play();
                }
                if(i==4)stats();
                if(i==5)fallback();
                if(i==6)soundMenu();
                if(i==7)theater.subs();
                if(i==8)theater.options();
                if(i==9)Lounge.favorite(this,getIntent().getStringExtra("historyLink"),getIntent().getStringExtra("historyTitle"));
            }).show();
    }
    @Override public void onResume(){super.onResume();Remote.enter(this);}
    @Override public void onPause(){Remote.leave(this);Lounge.cover(this);super.onPause();}
    void toggleSubs(){
        if(player==null)return;
        TrackSelectionParameters t=player.getTrackSelectionParameters();
        boolean off=t.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT);
        player.setTrackSelectionParameters(t.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT,!off).build());
        Quick.say(this,off?"Bật phụ đề nếu có":"Đã tắt phụ đề");
    }
    private static int httpStatus(Throwable e){
        for(Throwable cause=e;cause!=null;cause=cause.getCause()){
            if(cause instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException){
                int code=((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)cause).responseCode;
                return code;
            }
        }
        return 0;
    }
    private boolean expired(Throwable e){
        for(Throwable t=e;t!=null;t=t.getCause()){
            if(t instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException){
                int c=((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)t).responseCode;return c==401||c==403||c==404||c==410||c==429;}
            if(t.getMessage()!=null&&t.getMessage().startsWith(HTML))return true;
        }
        return false;
    }
    private boolean cloud(){return getIntent().getBooleanExtra("cloud",false);}
    private String name(){String t=getIntent().getStringExtra("historyTitle");return t==null?"":t+": ";}
    private void fallback(){
        if(switching || player==null || isFinishing())return;
        if(BuildConfig.LITE){
            if(error==null||!error.isShowing())error=Sheet.show(this,"Vela Lite","Định dạng này có thể cần VLC. Cài bản đầy đủ để dùng bộ giải mã dự phòng.",new String[]{"Trở về"},this::finish);
            return;
        }
        switching=true;
        long pos=player.getCurrentPosition();save(false);
        screen.setPlayer(null);player.release();player=null;releaseReaders();
        startActivity(new Intent(this,VlcScreen.class).setData(original==null?getIntent().getData():android.net.Uri.parse(original.url(getIntent().getDataString())))
            .putExtra("cloud",cloud()).putExtra("bytes",getIntent().getLongExtra("bytes",0))
            .putExtra("historyLink",getIntent().getStringExtra("historyLink"))
            .putExtra("historyTitle",getIntent().getStringExtra("historyTitle"))
            .putExtra("sleepAt",deadline).putExtra("pos",pos).addFlags(Intent.FLAG_ACTIVITY_FORWARD_RESULT));
        finish();
    }
    private void offerVlc(){screen.post(this::fallback);}
    private Dialog error;
    private final SeekPlan steps=new SeekPlan();
    private android.widget.TextView badge;
    private final Runnable commitSeek=()->{
        long next=steps.take();badge.setVisibility(View.GONE);
        if(next>=0 && player!=null && player.isCurrentMediaItemSeekable() && error==null){
            seekStart=android.os.SystemClock.elapsedRealtime();
            player.setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC);
            theater.seekUntil=seekStart+12000;
            player.seekTo(next);
            player.setSeekParameters(androidx.media3.exoplayer.SeekParameters.DEFAULT);
        }
    };
    private void clearSeek(){
        handler.removeCallbacks(commitSeek);steps.take();badge.setVisibility(View.GONE);
    }
    private void jump(boolean forward,int repeat,long held){
        int seconds=Core.stride(held);
        long duration=player.getDuration(),next=steps.move(player.getCurrentPosition(),duration,forward,seconds);
        badge.setText((forward?"＋":"−")+seconds+"   "+Quick.clock(next)+(duration>0?"   /   "+Quick.clock(duration):""));
        badge.setVisibility(View.VISIBLE);handler.removeCallbacks(commitSeek);handler.postDelayed(commitSeek,repeat>0?720:155);
    }
    private static final OkHttpClient DRIVE=HTTP.newBuilder().cookieJar(Guest.DOWNLOAD)
        .protocols(java.util.Collections.singletonList(Protocol.HTTP_1_1))
        .readTimeout(40,TimeUnit.SECONDS)
        .addInterceptor(chain->{
            Request.Builder r=chain.request().newBuilder().header("Accept-Encoding","identity");
            if(chain.request().header("Range")==null)r.header("Range","bytes=0-");
            Request req=r.build();
            Response response=chain.proceed(req);
            if(SeekPlan.ignoredRange(req.header("Range"),response.code())){
                response.close();throw new IOException("RANGE_IGNORED");
            }
            return response;
        }).build();
    private String explain(PlaybackException failure){
        for(Throwable t=failure;t!=null;t=t.getCause()){
            if(t instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException){
                int code=((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)t).responseCode;
                if(HayFeed.saved(getIntent().getStringExtra("historyLink"))!=null)
                    return "Nguồn phim trả về HTTP "+code+". Chọn Đổi nguồn để tìm lại đúng tập đang xem.";
                if(code==403||code==429){
                    byte[] data=((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)t).responseBody;
                    if(data!=null){
                        String reason=Signal.refusal(new String(data,0,Math.min(65536,data.length),java.nio.charset.StandardCharsets.UTF_8));
                        if(reason!=null)return reason+" (HTTP "+code+")";
                    }
                }
                if(code==401)return "Cần đăng nhập lại bằng tài khoản có quyền truy cập (HTTP 401).";
                if(code==403)return "Máy chủ từ chối tệp gốc (HTTP 403). Kiểm tra quyền tải và hạn mức của tệp.";
                if(code==404)return "Không tìm thấy tệp hoặc tài khoản chưa có quyền xem (HTTP 404).";
                if(code==429)return "Máy chủ đang giới hạn lượt truy cập. Hãy thử lại sau (HTTP 429).";
                return "Máy chủ trả về HTTP "+code+". Hãy thử kết nối lại.";
            }
            if(t instanceof java.net.UnknownHostException)return "Không tìm thấy máy chủ. Kiểm tra Wi-Fi và DNS.";
            if(t instanceof javax.net.ssl.SSLException)return "Không xác thực được kết nối HTTPS. Kiểm tra ngày giờ trên thiết bị.";
            if(t instanceof java.io.InterruptedIOException)return "Máy chủ phản hồi quá chậm. Kiểm tra kết nối mạng rồi thử lại.";
            if("RANGE_IGNORED".equals(t.getMessage()))return "Drive không trả về đoạn video đã yêu cầu. Kết nối lại để tránh tải từ đầu.";
            if(t.getMessage()!=null&&t.getMessage().startsWith(HTML)){
                String why=t.getMessage().substring(HTML.length());
                if(why.startsWith("DRIVE "))return why.substring(6);
                if(HayFeed.saved(getIntent().getStringExtra("historyLink"))!=null)
                    return "Máy chủ trả về trang web thay cho video. Hãy chọn Đổi nguồn để thử lại đúng tập.";
                String limit=PublicDrive.limit(why);
                if(limit!=null)return limit;
                return "Máy chủ trả về trang web thay cho video"+(why.isEmpty()?"":" ("+why+")")+". Thử Trình phát Drive hoặc lấy lại liên kết.";
            }
        }
        Throwable root=failure;while(root.getCause()!=null)root=root.getCause();
        return "Không đọc được dữ liệu video. Kiểm tra mạng hoặc thử lại sau. ("+failure.errorCode+" · "+root.getClass().getSimpleName()+")";
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        screen=new PlayerView(this);
        screen.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        screen.setShowSubtitleButton(true);
        screen.setControllerShowTimeoutMs(3500);
        badge=new android.widget.TextView(this);badge.setTextColor(Ui.GOLD);badge.setTextSize(20);
        badge.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        int unit=Math.round(12*getResources().getDisplayMetrics().density);
        android.graphics.drawable.GradientDrawable panel=new android.graphics.drawable.GradientDrawable();
        panel.setColor(0xe60b0d12);panel.setCornerRadius(unit*2);badge.setBackground(panel);
        badge.setPadding(unit*2,unit,unit*2,unit);badge.setVisibility(View.GONE);
        screen.addView(badge,new android.widget.FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        screen.setKeepContentOnPlayerReset(true);
        setContentView(screen);screen.requestFocus();
        position=getIntent().getLongExtra("startAt",0);
        if(state!=null){position=state.getLong("pos");resume=state.getBoolean("resume",true);}
    }
    @Override public void onStart(){
        super.onStart();Art.playback(true);
        if(getIntent().getData()==null || !"https".equals(getIntent().getScheme())){finish();return;}
        ActivityManager am=getSystemService(ActivityManager.class);
        profile=new TvProfile(am);
        int mb=profile.targetMb;
        boolean steady=Quick.steady(this);
        firstFrame=0;
        if(deadline!=0)handler.postDelayed(sleep,Math.max(0,deadline-android.os.SystemClock.elapsedRealtime()));
        handler.postDelayed(checkpoint,20000);
        theater=new Theater(this,steady);theater.style();
        DefaultLoadControl load=theater.load(mb,profile.sony);
        androidx.media3.exoplayer.upstream.DefaultBandwidthMeter meter=new androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.Builder(this).build();
        meter.addEventListener(handler,(elapsed,bytes,estimate)->{if(theater!=null&&bytes>0)theater.network=estimate;});
        OkHttpClient client=cloud()?Cloud.STREAM:HTTP;
        if(!cloud()&&"drive.usercontent.google.com".equalsIgnoreCase(getIntent().getData().getHost())){
            Theater session=theater;
            original=new DriveMedia(PublicDrive.parse(getIntent().getStringExtra("historyLink")));
            client=DRIVE.newBuilder().addInterceptor(original).addInterceptor(chain->{
                Response response=chain.proceed(chain.request());
                String range=response.header("Content-Range","");
                try{
                    long size=response.code()==206?Long.parseLong(range.substring(range.lastIndexOf('/')+1)):
                        response.code()==200?Long.parseLong(response.header("Content-Length","0")):0;
                    if(size>0)session.totalBytes=size;
                }catch(NumberFormatException ignored){}
                return response;
            }).build();
        }
        if(HayFeed.saved(getIntent().getStringExtra("historyLink"))!=null){
            client=client.newBuilder().addInterceptor(chain->{
                Response response=chain.proceed(chain.request());
                String type=response.header("Content-Type","").toLowerCase(java.util.Locale.ROOT);
                if(response.isSuccessful()&&(type.startsWith("video/")||type.startsWith("audio/")||type.startsWith("application/octet-stream"))
                    &&!response.request().url().encodedPath().endsWith(".m3u8"))
                    mediaHost=response.request().url().host();
                return response;
            }).build();
        }
        if(cloud()||original!=null){
            transfer=cloud()?"Tài khoản · Tệp gốc":"Drive · Tệp gốc";
            String kind=transfer;
            client=client.newBuilder().addInterceptor(chain->{
                Response response=chain.proceed(chain.request());
                int status=response.code();
                transfer=kind+"  ·  HTTP "+status+(status==206?"  ·  Đã nhận đoạn tệp":status==200?"  ·  Phản hồi toàn tệp":"");
                return response;
            }).build();
        }
        OkHttpDataSource.Factory source=new OkHttpDataSource.Factory(client).setUserAgent("VelaTV/1.7");
        String host=getIntent().getData().getHost();
        boolean drive=cloud() || "drive.usercontent.google.com".equalsIgnoreCase(host);
        DataSource.Factory transport=source;
        if(drive){pool=new DriveSource.Pool(source);transport=pool;}

        player=new ExoPlayer.Builder(this,theater).setLoadControl(load).setBandwidthMeter(meter)
            .setVideoChangeFrameRateStrategy(theater.cinema?C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS:C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
            .setMediaSourceFactory(new DefaultMediaSourceFactory(transport))
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),true)
            .setSeekBackIncrementMs(10000).setSeekForwardIncrementMs(10000).build();
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
            .setPreferredAudioLanguages("vi","vie").setPreferredTextLanguages("vi","vie").build());
        screen.setPlayer(player);
        if(!Quick.settings(this).getBoolean("tip9",false)){
            Quick.say(this,"← → Tua 10 giây    •    ↓ Tốc độ và hẹn giờ    •    ↑ Thông tin");
            Quick.settings(this).edit().putBoolean("tip9",true).apply();
        }
        player.addListener(new Player.Listener(){
            @Override public void onRenderedFirstFrame(){
                theater.measure();
                if(seekStart>0){seekMs=android.os.SystemClock.elapsedRealtime()-seekStart;seekStart=0;}
                if(firstFrame==0&&drive&&player!=null){
                    String link=getIntent().getStringExtra("historyLink");
                    if(link!=null){
                        PublicDrive f=PublicDrive.parse(link);
                        if(f!=null)Quick.settings(Cinema.this).edit().putBoolean("oauth."+f.id,cloud()).apply();
                    }
                    Format video=player.getVideoFormat();
                    if(video!=null&&video.width>0&&video.height>0)
                        Quick.say(Cinema.this,"Tệp gốc  ·  "+video.width+" × "+video.height);
                }
                if(firstFrame==0)firstFrame=Math.max(1,android.os.SystemClock.elapsedRealtime()-opened);
            }
            @Override public void onPlaybackStateChanged(int state){if(state==Player.STATE_ENDED)theater.finishEpisode();else if(state==Player.STATE_READY&&player!=null&&player.getCurrentPosition()<1500)theater.ended=false;}
            @Override public void onIsPlayingChanged(boolean active){screen.setKeepScreenOn(active);handler.removeCallbacks(resetRetries);
                handler.removeCallbacks(pulse);
                if(active){handler.postDelayed(resetRetries,30000);handler.post(pulse);}}
            @Override public void onTracksChanged(Tracks tracks){
                theater.measure();
                if(tracks.containsType(C.TRACK_TYPE_VIDEO) && !tracks.isTypeSupported(C.TRACK_TYPE_VIDEO) ||
                   tracks.containsType(C.TRACK_TYPE_AUDIO) && !tracks.isTypeSupported(C.TRACK_TYPE_AUDIO))offerVlc();
            }
            @Override public void onPlayerError(PlaybackException e){
                if(isFinishing() || error!=null || switching)return;
                clearSeek();
                Throwable root=e;while(root.getCause()!=null)root=root.getCause();
                ErrorLog.add(Cinema.this,"Phim",name()+explain(e)+"  ["+e.errorCode+" · "+root.getClass().getSimpleName()+"]  "+getIntent().getData());
                if(e.errorCode>=3000 && e.errorCode<6000){offerVlc();return;}
                long mark=firstFrame==0?position:player.getCurrentPosition();
                int status=httpStatus(e);
                if(firstFrame==0&&!getIntent().getBooleanExtra("hayRetried",false)&&
                    HayFeed.saved(getIntent().getStringExtra("historyLink"))!=null&&(status==404||status==410)){
                    switching=true;
                    setResult(RESULT_OK,new Intent().putExtra("position",mark).putExtra("sourceHttp",status));finish();return;
                }
                if(!cloud()&&drive&&getIntent().hasExtra("historyLink")&&firstFrame>0&&!explain(e).contains("429")&&!explain(e).contains("hết lượt tải")&&!getIntent().getBooleanExtra("renewed",false)&&expired(e)){
                    switching=true;Quick.say(Cinema.this,"Đang lấy lại liên kết Drive…");
                    setResult(RESULT_FIRST_USER,new Intent().putExtra("position",mark).putExtra("autoRenew",true)
                        .putExtra("title",getIntent().getStringExtra("historyTitle")));finish();return;
                }
                if(!cloud()&&drive&&getIntent().hasExtra("historyLink")&&expired(e)){
                    switching=true;
                    setResult(RESULT_FIRST_USER+2,new Intent().putExtra("position",mark)
                        .putExtra("why",explain(e)).putExtra("title",getIntent().getStringExtra("historyTitle")));
                    finish();return;
                }
                if((e.errorCode==2001||e.errorCode==2002)&&retries<6&&!explain(e).contains("không trả về")&&!explain(e).contains("hết lượt tải")){
                    int wait=Math.min(8000,900<<retries++);boolean playing=player.getPlayWhenReady();
                    Quick.say(Cinema.this,"Đang nối lại  ·  "+retries+"/6  ·  "+Quick.clock(mark));
                    handler.postDelayed(()->{if(player!=null&&!isFinishing()&&!switching){
                        player.seekTo(mark);player.prepare();player.setPlayWhenReady(playing);
                    }},wait);return;
                }
                boolean hay=HayFeed.saved(getIntent().getStringExtra("historyLink"))!=null;
                boolean renew=!cloud() && drive && getIntent().hasExtra("historyLink");
                error=Sheet.show(Cinema.this,"Chưa thể phát video",explain(e)+(mark>0?"\nVị trí xem  ·  "+Quick.clock(mark):"")+"\nVela TV "+Guest.version(Cinema.this),
                    new String[]{renew?"Kết nối lại":"Thử lại","Thử VLC",cloud()?"Trở về":renew?(Quick.settings(Cinema.this).getBoolean("strict",false)?"Trở về":"Xem trước Drive"):hay?"Đổi nguồn":"Mở trang"},
                    ()->{
                        error=null;
                        if(renew){
                            setResult(RESULT_FIRST_USER,new Intent().putExtra("position",mark).putExtra("title",getIntent().getStringExtra("historyTitle")));finish();
                        }else if(player!=null){player.prepare();player.play();}
                    },()->fallback(),()->{if(hay)setResult(RESULT_OK,new Intent().putExtra("position",mark).putExtra("sourceHttp",status));
                        else if(!cloud()&&(!renew||!Quick.settings(Cinema.this).getBoolean("strict",false)))setResult(RESULT_OK);
                        finish();});
                error.setOnCancelListener(d->finish());
            }
        });
        MediaItem item=MediaItem.fromUri(getIntent().getData());
        if(HayFeed.saved(getIntent().getStringExtra("historyLink"))!=null)
            item=item.buildUpon().setMimeType(MimeTypes.APPLICATION_M3U8).build();
        player.setMediaItem(item);
        if(position>0)player.seekTo(position);
        opened=android.os.SystemClock.elapsedRealtime();player.prepare();player.setPlayWhenReady(resume);
    }
    @Override public void onBackPressed(){
        if(steps.pending()){clearSeek();return;}
        if(screen.isControllerFullyVisible()){screen.hideController();return;}
        if(player!=null)save(player.getPlaybackState()==Player.STATE_ENDED);
        finish();
    }
    private boolean consumeOk;
    private long lastRepeat;
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(player==null)return super.dispatchKeyEvent(e);
        int k=e.getKeyCode();boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        boolean hidden=!screen.isControllerFullyVisible();
        boolean left=k==KeyEvent.KEYCODE_MEDIA_REWIND || (hidden&&k==KeyEvent.KEYCODE_DPAD_LEFT);
        boolean right=k==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD || (hidden&&k==KeyEvent.KEYCODE_DPAD_RIGHT);
        if(left||right){
            if(!down&&e.getAction()==KeyEvent.ACTION_UP&&e.getEventTime()-e.getDownTime()>350&&steps.pending()){handler.removeCallbacks(commitSeek);commitSeek.run();}
            if(down&&player.isCurrentMediaItemSeekable()&&(e.getRepeatCount()==0||e.getEventTime()-lastRepeat>=Math.min(650,150+(e.getEventTime()-e.getDownTime())/8))){
                lastRepeat=e.getEventTime();jump(right,e.getRepeatCount(),e.getEventTime()-e.getDownTime());
            }
            return true;
        }
        if(k==KeyEvent.KEYCODE_BACK){
            if(e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled())onBackPressed();
            return true;
        }
        if(steps.pending() && down){handler.removeCallbacks(commitSeek);commitSeek.run();}
        if(k==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE){if(down&&e.getRepeatCount()==0){if(player.getPlayWhenReady())player.pause();else player.play();}return true;}
        if(k==KeyEvent.KEYCODE_INFO || (k==KeyEvent.KEYCODE_DPAD_UP && hidden)){
            if(down && e.getRepeatCount()==0)stats();
            return true;
        }
        if(k==KeyEvent.KEYCODE_MENU || (k==KeyEvent.KEYCODE_DPAD_DOWN && hidden)){
            if(down && e.getRepeatCount()==0)controls();
            return true;
        }
        if(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER){
            if(down&&e.getRepeatCount()==0)consumeOk=hidden;
            if(consumeOk){
                if(down&&e.getRepeatCount()==0){
                    if(player.getPlayWhenReady()){player.pause();screen.showController();}
                    else player.play();
                }
                if(!down)consumeOk=false;
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        out.putLong("pos",player==null?position:player.getCurrentPosition());
        out.putBoolean("resume",player==null?resume:player.getPlayWhenReady());
    }
    @Override public void onStop(){
        if(info!=null)info.dismiss();if(theater!=null)theater.cancelCountdown();clearSeek();handler.removeCallbacksAndMessages(null);
        if(error!=null){error.dismiss();error=null;}
        if(player!=null){
            save(player.getPlaybackState()==Player.STATE_ENDED);position=player.getCurrentPosition();resume=player.getPlayWhenReady();
            screen.setPlayer(null);player.release();player=null;releaseReaders();
        }
        HomeRow.sync(this);
        screen.setKeepScreenOn(false);Art.playback(false);super.onStop();
    }
}
