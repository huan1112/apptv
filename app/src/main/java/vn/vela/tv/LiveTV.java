package vn.vela.tv;
import android.app.Activity;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import android.content.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

public final class LiveTV extends Activity {
    private FrameLayout root;
    private LinearLayout page;
    private int last,previous=-1,attempt,preferred;
    TvBook book;
    String[] sources;
    /** Selected group: "" for all, STARS for favourites, else a group title. */
    private static final String STARS="★";
    private String tab="";
    /** Channels of the selected group; surfing stays inside it. */
    private final java.util.ArrayList<Integer> order=new java.util.ArrayList<>();
    private boolean stale;
    String digits="";
    final Runnable pick=()->{
        if(digits.isEmpty())return;
        int n=Integer.parseInt(digits)-1;digits="";
        if(n>=0&&n<book.size())watch(n);else note("Không có số kênh này");
    };
    void cancelDigits(){root.removeCallbacks(pick);digits="";}
    void reload(){String key=book==null?getPreferences(0).getString("lastKey",null):book.key(last);renew(key);previous=-1;tab="";guide();}
    private void renew(String key){book=new TvBook(this);last=book.find(key,last<Channels.names.length?last:0);stale=false;}
    /** New free channels arrived: show them now in the guide, or next time it opens. */
    /** The schedule changed. Only the visible cards are redrawn. */
    void guideReady(){if(!direct)cards.notifyDataSetChanged();}
    void freshen(){if(direct){stale=true;return;}String key=book.key(last),before=previous<0?null:book.key(previous);renew(key);previous=before==null?-1:book.find(before,0);guide();}
    private void remember(int n){getPreferences(0).edit().putInt("last",n).putString("lastKey",book.key(n)).apply();}
    private int next(int from,int step){
        int at=order.indexOf(from);if(at<0||order.size()<2)return book.shift(from,step);
        // Step over channels that failed today.
        for(int i=0;i<order.size();i++){at=Math.floorMod(at+step,order.size());if(!book.bad(order.get(at)))break;}
        return order.get(at);
    }
    void recall(){if(previous>=0&&previous<book.size())watch(previous);else note("Chưa có kênh trước");}
    void details(){
        String on=book.playing(last),later=book.later(last,7);
        String msg=(on.isEmpty()?"":"Đang chiếu   "+on+"\n\n")+later;if(msg.isEmpty())msg="Chưa có lịch cho kênh này.\n";
        if(player!=null){
            androidx.media3.common.Format f=player.getVideoFormat();
            msg+="\nNguồn "+(attempt+1)+"/"+sources.length+"   ·   "+Uri.parse(sources[attempt]).getHost()+
                 "\n"+(f==null?"Đang đọc hình ảnh":f.width+" × "+f.height+"   "+f.sampleMimeType)+"   ·   Đệm "+player.getTotalBufferedDuration()/1000+" giây";
        }
        new android.app.AlertDialog.Builder(this).setTitle(book.label(last)).setMessage(msg).setPositiveButton("Đóng",null).show();
    }
    void pauseTv(){if(player!=null){if(player.getPlayWhenReady())player.pause();else player.play();}}
    private boolean active;
    private androidx.media3.datasource.okhttp.OkHttpDataSource.Factory http;
    // Only streams are played. No web page is ever shown.
    private HiddenPage hunt;
    private boolean asked;
    /** Set while playing the address read from the broadcaster; kept in RAM only, it usually expires. */
    private java.util.Map<String,String> headers;
    private final Recovery recovery=new Recovery();
    private String[] counted;
    private ExoPlayer player;
    private long tuningStart;
    private String scoreKey(String uri){return "metric."+book.key(last)+"."+Integer.toHexString(uri.hashCode());}
    private final Runnable settled=this::onStable;
    private void onStable(){
        recovery.stable();
        if(headers!=null||player==null||!player.isPlaying())return;
        androidx.media3.common.Format f=player.getVideoFormat();
        String k=scoreKey(sources[attempt]);
        int score=Core.score(firstPlay,f==null?0:f.height,0);
        book.p.edit().putInt(k,(score+book.p.getInt(k,score))/2).putLong(k+".time",System.currentTimeMillis()).apply();
    };
    private long firstPlay;
    private final Runnable sleepTV=()->{if(player!=null)player.pause();finish();};
    private void sleepMenu(){
        new android.app.AlertDialog.Builder(this).setTitle("Hẹn dừng truyền hình")
            .setItems(new String[]{"Hủy hẹn","30 phút","60 phút","90 phút"},(d,i)->{
                root.removeCallbacks(sleepTV);
                if(i>0)root.postDelayed(sleepTV,i*1800000L);
                note(i==0?"Đã hủy hẹn":"Dừng sau "+(i*30)+" phút");
            }).show();
    }
    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private Button button(String title,Runnable action){
        Button b=new Button(this);b.setText(title);Ui.card(b,Ui.PANEL,Ui.TEXT);b.setTextSize(14);
        b.setOnClickListener(v->action.run());return b;
    }
    private TextView label(String text,int size,int color){
        TextView t=new TextView(this);t.setTextColor(color);t.setTextSize(size);t.setText(text);t.setGravity(Gravity.CENTER_VERTICAL);return t;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);root=new FrameLayout(this);root.setBackgroundColor(Ui.INK);setContentView(root);
        page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);root.addView(page);
        last=getPreferences(0).getInt("last",0);reload();
        String before=getPreferences(0).getString("previousKey",null);if(before!=null){int k=book.find(before,-1);previous=book.key(k).equals(before)?k:-1;}
        book.refreshFree(getIntent().getBooleanExtra("refreshFree",false),this::freshen);book.refreshGuide(false,this::guideReady);
        int requested=getIntent().getIntExtra("channel",getIntent().getBooleanExtra("resumeTV",false)?last:-1);
        if(state==null&&requested>=0&&requested<book.size())watch(requested);
        if(state!=null&&state.getBoolean("watch"))watch(last);
        String list=getIntent().getStringExtra("import");
        if(state==null&&list!=null)book.ask(false,list);
    }
    private void guide(){
        release();if(stale)renew(book.key(last));
        page.removeAllViews();page.setPadding(0,0,0,0);
        LinearLayout split=new LinearLayout(this);Ui.open(split,page);page.addView(split,new LinearLayout.LayoutParams(-1,-1));
        // Left: groups.
        LinearLayout side=new LinearLayout(this);side.setOrientation(LinearLayout.VERTICAL);side.setBackgroundColor(0xff10131a);
        side.setPadding(dp(14),dp(18),dp(14),dp(12));split.addView(side,new LinearLayout.LayoutParams(dp(224),-1));
        TextView head=Ui.text(this,"Truyền hình",21,Ui.TEXT,Ui.MEDIUM);head.setPadding(dp(10),0,0,dp(10));side.addView(head);
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);side.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);list.setPadding(dp(6),dp(4),dp(6),dp(4));scroll.addView(list);Ui.open(list,scroll);
        java.util.LinkedHashMap<String,Integer> groups=new java.util.LinkedHashMap<>();int starred=0;
        for(int i=0;i<book.size();i++){groups.merge(book.group(i),1,Integer::sum);if(book.star(i))starred++;}
        if(!tab.isEmpty()&&!tab.equals(STARS)&&!groups.containsKey(tab))tab="";
        group(list,"","Tất cả",book.size());group(list,STARS,"Yêu thích",starred);
        for(java.util.Map.Entry<String,Integer> e:groups.entrySet())group(list,e.getKey(),e.getKey(),e.getValue());
        side(side,"＋  Đài miễn phí",book::freeMenu);side(side,"IPTV và lịch phát",book::menu);side(side,"‹  Trang chủ",this::finish);
        // Right: channels.
        LinearLayout main=new LinearLayout(this);main.setOrientation(LinearLayout.VERTICAL);main.setPadding(dp(18),dp(18),dp(18),0);
        split.addView(main,new LinearLayout.LayoutParams(0,-1,1));
        title=Ui.text(this,"",17,Ui.TEXT,Ui.MEDIUM);title.setPadding(dp(6),0,0,dp(8));main.addView(title);
        FrameLayout body=new FrameLayout(this);main.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        grid=new GridView(this);grid.setNumColumns(getResources().getConfiguration().screenWidthDp<840?2:3);
        grid.setHorizontalSpacing(dp(10));grid.setVerticalSpacing(dp(10));grid.setPadding(dp(6),dp(6),dp(6),dp(24));grid.setClipToPadding(false);
        grid.setSelector(new ColorDrawable(0));grid.setVerticalScrollBarEnabled(false);grid.setAdapter(cards);
        grid.setOnFocusChangeListener((v,on)->{View x=grid.getSelectedView();if(x!=null)x.setSelected(on);});
        grid.setOnItemClickListener((g,v,at,id)->watch(order.get(at)));
        grid.setOnItemLongClickListener((g,v,at,id)->{
            book.toggle(order.get(at));
            if(tab.equals(STARS)){guide();return true;}
            cards.notifyDataSetChanged();return true;
        });
        body.addView(grid,-1,-1);
        empty=Ui.text(this,"Giữ OK trên một kênh để thêm vào yêu thích.",16,Ui.MUTED,Ui.LIGHT);empty.setGravity(Gravity.CENTER);body.addView(empty,-1,-1);
        TextView keys=Ui.text(this,"OK  Xem      Giữ OK  Yêu thích      0–9  Nhập số kênh",13,Ui.MUTED,Ui.LIGHT);
        keys.setPadding(dp(6),dp(6),0,dp(10));main.addView(keys);
        fill();
        int at=order.indexOf(last);
        if(at>=0){grid.setSelection(at);grid.requestFocus();}
        else if(!order.isEmpty())grid.requestFocus();
        else list.getChildAt(1).requestFocus();
    }
    private GridView grid;
    private TextView title,empty;
    private final java.util.ArrayList<Button> tabs=new java.util.ArrayList<>();
    private void side(LinearLayout side,String text,Runnable action){
        Button b=button(text,action);b.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(40));p.topMargin=dp(6);side.addView(b,p);
    }
    private void group(LinearLayout list,String key,String name,int count){
        if(list.getChildCount()==0)tabs.clear();
        Button b=new Button(this);b.setText(name+"   "+count);b.setTag(key);
        Ui.card(b,0,Ui.MUTED);b.setTextSize(15);b.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        b.setOnClickListener(v->{tab=key;fill();if(!order.isEmpty()){grid.setSelection(0);grid.requestFocus();}});
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(42));p.bottomMargin=dp(4);list.addView(b,p);tabs.add(b);
    }
    private void fill(){
        order.clear();String name=tab.isEmpty()?"Tất cả kênh":tab.equals(STARS)?"Yêu thích":tab;
        for(int i=0;i<book.size();i++)if(tab.isEmpty()||(tab.equals(STARS)?book.star(i):book.group(i).equals(tab)))order.add(i);
        for(Button b:tabs)b.setTextColor(Ui.ink(tab.equals(b.getTag())?Ui.GOLD:Ui.MUTED));
        title.setText(name+"  ·  "+order.size());empty.setVisibility(order.isEmpty()?View.VISIBLE:View.GONE);
        cards.notifyDataSetChanged();
    }
    private final class Card extends LinearLayout {
        final TextView number,name,show;final ImageView logo;final TextView initial;int part;private final android.graphics.Paint paint=new android.graphics.Paint(1);
        Card(){
            super(LiveTV.this);setGravity(Gravity.CENTER_VERTICAL);setPadding(dp(12),0,dp(8),0);
            setBackground(Ui.states(LiveTV.this,Ui.PANEL,14));setLayoutParams(new AbsListView.LayoutParams(-1,dp(68)));
            number=Ui.text(LiveTV.this,"",15,Ui.GOLD,Ui.LIGHT);number.setTextColor(Ui.ink(Ui.GOLD));addView(number,new LayoutParams(dp(28),-2));
            // A light plate keeps dark logos readable.
            FrameLayout plate=new FrameLayout(LiveTV.this);plate.setBackground(Ui.box(LiveTV.this,0xffeceae4,0,8));int p=dp(5);plate.setPadding(p,p,p,p);
            initial=Ui.text(LiveTV.this,"",12,Ui.INK,Ui.MEDIUM);initial.setGravity(Gravity.CENTER);plate.addView(initial,-1,-1);
            logo=new ImageView(LiveTV.this);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);logo.setBackgroundColor(0xffeceae4);logo.setVisibility(View.INVISIBLE);plate.addView(logo,-1,-1);
            LayoutParams q=new LayoutParams(dp(56),dp(40));q.rightMargin=dp(10);addView(plate,q);
            LinearLayout words=new LinearLayout(LiveTV.this);words.setOrientation(VERTICAL);addView(words,new LayoutParams(0,-2,1));
            name=Ui.text(LiveTV.this,"",15,Ui.TEXT,Ui.MEDIUM);name.setSingleLine(false);name.setMaxLines(2);name.setTextColor(Ui.ink(Ui.TEXT));words.addView(name);
            show=Ui.text(LiveTV.this,"",12,Ui.MUTED,Ui.LIGHT);show.setTextColor(Ui.ink(Ui.MUTED));words.addView(show);
        }
        @Override protected void dispatchDraw(android.graphics.Canvas c){
            super.dispatchDraw(c);if(part<=0)return;
            float l=dp(14),r=getWidth()-dp(14),y=getHeight()-dp(5);
            paint.setColor(0x33808080);c.drawRect(l,y,r,y+dp(2),paint);paint.setColor(0xffc79a4b);c.drawRect(l,y,l+(r-l)*part/100f,y+dp(2),paint);
        }
    }
    private static String short3(String name){
        String first=name.trim().split("[ ·]")[0];if(first.length()>1&&first.length()<=6)return first;
        StringBuilder b=new StringBuilder();for(String w:name.trim().split("\\s+"))if(b.length()<3&&Character.isLetterOrDigit(w.charAt(0)))b.append(Character.toUpperCase(w.charAt(0)));return b.toString();
    }
    private final BaseAdapter cards=new BaseAdapter(){
        @Override public int getCount(){return order.size();}
        @Override public Object getItem(int at){return order.get(at);}
        @Override public long getItemId(int at){return at;}
        @Override public View getView(int at,View old,ViewGroup parent){
            Card c=old instanceof Card?(Card)old:new Card();int n=order.get(at);boolean bad=book.bad(n);
            c.number.setText(Integer.toString(n+1));c.name.setText((book.star(n)?"★ ":"")+book.channels.get(n)[0].replace(" · ","\n"));
            String art=book.logo(n);c.initial.setText(short3(book.channels.get(n)[0]));
            c.logo.setVisibility(View.INVISIBLE);Art.into(c.logo,art,dp(62),()->c.logo.setVisibility(View.VISIBLE));
            int part=bad?0:book.part(n);if(part!=c.part){c.part=part;c.invalidate();}
            String s=bad?"Hôm nay chưa phát được":book.playing(n);
            if(s.isEmpty()){int k=book.count(n);s=(tab.isEmpty()||tab.equals(STARS)?book.group(n)+"  ·  ":"")+k+" nguồn";}
            c.show.setText(s);c.show.setVisibility(s.isEmpty()?View.GONE:View.VISIBLE);c.setAlpha(bad?.5f:1);
            return c;
        }
    };
    private void unavailable(int n){
        disarm();
        // Last resort for the built-in channels: the broadcaster's own stream, read without showing its page.
        // Asked once per viewing, and again when a link that had been playing steadily expires.
        if(n<Channels.names.length&&(!asked||recovery.proven)&&online()){askBroadcaster(n);return;}
        gaveUp(n);
    }
    private void askBroadcaster(int n){
        asked=true;
        // This source is finished with, its listener must not report again.
        if(listener!=null&&player!=null){player.removeListener(listener);player.stop();}
        listener=null;switches.reset();
        badge(book.label(n)+"  ·  Đang lấy link của đài…",0);
        try{
            hunt=HiddenPage.open(this,root,Channels.url(n),new HiddenPage.Result(){
                @Override public void found(String url,java.util.Map<String,String> seen){
                    hunt=null;if(!active||last!=n)return;
                    headers=seen;sources=new String[]{url};attempt=0;startSource(n);
                }
                @Override public void missing(){hunt=null;if(active&&last==n)gaveUp(n);}
            });
        }catch(RuntimeException e){gaveUp(n);}  // A TV without a working WebView.
    }
    private void cancelHunt(){if(hunt!=null){hunt.close();hunt=null;}}
    private void gaveUp(int n){
        // Stay on the channel so the remote can move on without going back to the guide.
        boolean net=online();
        if(net&&!recovery.proven&&n>=Channels.names.length)book.mark(n,true);
        ErrorLog.add(this,"Truyền hình",book.label(n)+(net?": không phát được":": TV đang mất mạng"));
        badge(book.label(n)+(net?"  ·  Kênh này hiện không phát được  ·  ▲▼ đổi kênh  ·  OK tùy chọn":"  ·  TV đang mất mạng  ·  OK để thử lại"),0);
    }
    /** A channel is only blamed when the TV itself is online. */
    private boolean online(){
        android.net.ConnectivityManager m=getSystemService(android.net.ConnectivityManager.class);
        android.net.NetworkCapabilities c=m==null?null:m.getNetworkCapabilities(m.getActiveNetwork());
        return c!=null&&c.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }
    private TextView info;
    private androidx.media3.ui.PlayerView surface;
    private boolean direct,readyOnce;
    private Runnable timeout;
    private final Tuning.Switch switches=new Tuning.Switch();
    private Player.Listener listener;
    private final Runnable hide=()->{if(info!=null)info.setVisibility(View.GONE);};
    private void badge(String text,int ms){
        root.removeCallbacks(hide);
        if(info==null){
            info=label("",17,Ui.TEXT);
            info.setBackground(Ui.box(this,0xe6161a22,Ui.LINE,14));info.setTypeface(Ui.MEDIUM);info.setPadding(dp(8),0,dp(8),0);
            FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-2,dp(50),Gravity.BOTTOM|Gravity.START);
            p.setMargins(dp(28),0,dp(28),dp(28));root.addView(info,p);
        }
        info.setText("  "+text+"  ");info.setVisibility(View.VISIBLE);
        if(ms>0)root.postDelayed(hide,ms);
    }
    private final Runnable tune=()->{
        int n=switches.target;
        if(active&&n>=0){
            if(n==last&&player!=null&&player.isPlaying()){
                switches.target=-1;showFormat();
            }else watch(n);
        }
    };
    private void surf(int step){
        cancelDigits();int n=next(switches.target<0?last:switches.target,step);switches.target=n;
        root.removeCallbacks(tune);
        disarm();cancelHunt();
        badge(book.label(n),0);
        root.postDelayed(tune,Tuning.SURF_MS);
    }
    private void showFormat(){
        if(player==null)return;
        androidx.media3.common.Format f=player.getVideoFormat();
        badge(book.label(last)+(f!=null&&f.height>0?"  ·  "+f.height+"p":"")+"  ·  OK mở tùy chọn",2800);
    }
    private static final class LiveNetwork {
        static final okhttp3.OkHttpClient client=new okhttp3.OkHttpClient.Builder()
                .connectTimeout(3500,java.util.concurrent.TimeUnit.MILLISECONDS)
                .readTimeout(5500,java.util.concurrent.TimeUnit.MILLISECONDS)
                .followSslRedirects(false)
                .addInterceptor(chain->{
                    okhttp3.Response r=chain.proceed(chain.request());
                    if(r.isSuccessful()&&r.header("Content-Type","").regionMatches(true,0,"text/html",0,9)){
                        r.close();throw new java.io.IOException("Unexpected HTML");
                    }
                    return r;
                }).build();
    }
    private void setup(){
        page.removeAllViews();page.setPadding(0,0,0,0);
        surface=new androidx.media3.ui.PlayerView(this);
        page.addView(surface,-1,-1);surface.setBackgroundColor(0xff000000);surface.setUseController(false);surface.setKeepScreenOn(true);
        surface.setShowBuffering(androidx.media3.ui.PlayerView.SHOW_BUFFERING_ALWAYS);
        surface.setFocusable(true);surface.setFocusableInTouchMode(true);surface.requestFocus();
        surface.setOnClickListener(v->controls());
        android.app.ActivityManager am=(android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE);
        int mb=Tuning.bufferMb(am.getMemoryClass(),am.isLowRamDevice());if(new TvProfile(am).sony)mb=Math.max(mb,32);
        http=new androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(LiveNetwork.client);
        player=new ExoPlayer.Builder(this,new androidx.media3.exoplayer.DefaultRenderersFactory(this).setEnableDecoderFallback(true))
            .setAudioAttributes(new androidx.media3.common.AudioAttributes.Builder().setUsage(androidx.media3.common.C.USAGE_MEDIA).setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE).build(),true)
            .setMediaSourceFactory(new androidx.media3.exoplayer.source.DefaultMediaSourceFactory(http))
            .setLoadControl(new androidx.media3.exoplayer.DefaultLoadControl.Builder()
                .setBufferDurationsMs(4200,12000,650,1800).setTargetBufferBytes(mb*1048576).build()).build();
        surface.setPlayer(player);
        quality();
    }
    private void quality(){
        int quality=level();
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().setPreferredAudioLanguages("vi","vie").setPreferredTextLanguages("vi","vie")
            .setForceHighestSupportedBitrate(quality==2).setMaxVideoSize(quality==0?1280:Integer.MAX_VALUE,quality==0?720:Integer.MAX_VALUE)
            .setMaxVideoBitrate(quality==0?2500000:Integer.MAX_VALUE).build());
    }
    private void watch(int n){
        cancelDigits();book.cancel();
        if(last!=n){previous=last;getPreferences(0).edit().putString("previousKey",book.key(previous)).apply();}
        preferred=book.p.getInt("best."+book.key(n),0);
        String[] candidates=book.links(n,0);
        int high=Integer.MIN_VALUE,previousBest=preferred;
        for(int i=0;i<candidates.length;i++){
            String k="metric."+book.key(n)+"."+Integer.toHexString(candidates[i].hashCode());
            int score=System.currentTimeMillis()-book.p.getLong(k+".time",0)<86400000L?book.p.getInt(k,0):0;
            if(i==previousBest)score+=60;
            if(score>high){high=score;preferred=i;}
        }
        asked=false;headers=null;
        sources=book.links(n,preferred);attempt=0;startSource(n);
    }
    private void startSource(int n){
        if(player==null)release();
        root.removeCallbacks(tune);root.removeCallbacks(settled);switches.reset();disarm();cancelHunt();
        if(counted!=sources){counted=sources;recovery.reset();}
        final long stamp=switches.generation;
        last=n;direct=true;readyOnce=false;tuningStart=android.os.SystemClock.elapsedRealtime();
        try{
            if(player==null)setup();
            final ExoPlayer ex=player;http.setDefaultRequestProperties(headers!=null?headers:java.util.Collections.singletonMap("User-Agent","VelaTV/1.5"));
            if(listener!=null)ex.removeListener(listener);
            badge(book.label(n)+(headers!=null?"  ·  Link của đài":"  ·  Nguồn "+(attempt+1)+" / "+sources.length),0);
            androidx.media3.common.MediaItem.Builder item=new androidx.media3.common.MediaItem.Builder().setUri(sources[attempt]);
            if(sources[attempt].matches("(?i).*(#hls|\\.m3u8([?#].*)?)"))item.setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8);
            ex.setMediaItem(item.build());
            listener=new Player.Listener(){
                @Override public void onPlayerError(androidx.media3.common.PlaybackException e){fallback(ex,n,stamp);}
                @Override public void onPlaybackStateChanged(int state){
                    if(player!=ex||!switches.accepts(stamp))return;
                    if(state==Player.STATE_ENDED)fallback(ex,n,stamp);
                    if(state==Player.STATE_BUFFERING)arm(ex,n,stamp);
                    if(state==Player.STATE_READY)disarm();
                }
                @Override public void onPlayWhenReadyChanged(boolean wanted,int reason){
                    if(player!=ex||!switches.accepts(stamp))return;
                    // A paused channel is not a stalled one.
                    if(!wanted)disarm();else if(ex.getPlaybackState()==Player.STATE_BUFFERING)arm(ex,n,stamp);
                }
                @Override public void onIsPlayingChanged(boolean playing){
                    if(player!=ex||!switches.accepts(stamp))return;
                    root.removeCallbacks(settled);
                    if(!playing)return;
                    if(!readyOnce)firstPlay=android.os.SystemClock.elapsedRealtime()-tuningStart;disarm();readyOnce=true;root.postDelayed(settled,Recovery.STABLE_MS);
                    if(headers==null)book.p.edit().putInt("best."+book.key(n),(preferred+attempt)%sources.length).apply();
                    book.p.edit().putInt("recent",n).apply();
                    remember(n);book.mark(n,false);
                    showFormat();
                }
            };
            ex.addListener(listener);
            arm(ex,n,stamp);ex.prepare();ex.play();
        }catch(RuntimeException e){unavailable(n);}
    }
    private android.app.AlertDialog dialog;
    // 0 saves data, 1 follows the measured speed, 2 always takes the top rendition.
    private static final String[] LEVELS={"Tiết kiệm (tối đa 720p)","Tự động theo tốc độ mạng","Cao nhất"};
    private int level(){return getPreferences(0).getInt("level",1);}
    private void controls(){
        if(switches.target>=0){root.removeCallbacks(tune);tune.run();return;}
        if(player==null||dialog!=null)return;
        int n=last;
        dialog=new android.app.AlertDialog.Builder(this).setTitle(book.label(n))
            .setItems(new String[]{"Danh sách kênh","Kênh tiếp theo","Kênh trước","Chất lượng  ·  "+LEVELS[level()],"Thử lại","Thông tin và lịch phát sóng",book.star(n)?"Bỏ yêu thích":"★ Thêm yêu thích","Kênh vừa xem","Chọn nguồn  ·  có "+sources.length+" nguồn","Hẹn dừng TV"},(d,i)->{
                if(i==0)guide();
                if(i==1||i==2)watch(next(n,i==1?1:-1));
                if(i==3){int q=(level()+1)%3;getPreferences(0).edit().putInt("level",q).apply();quality();badge(LEVELS[q],2200);}
                if(i==4)watch(n);
                if(i==5)details();
                if(i==6)book.toggle(n);
                if(i==7)recall();
                if(i==8)pickSource(n);if(i==9)sleepMenu();
            }).create();
        dialog.setOnDismissListener(d->{if(dialog==d)dialog=null;});dialog.show();
    }
    private void pickSource(int n){
        String[] all=book.links(n,0),names=new String[all.length];int now=Math.floorMod(preferred+attempt,all.length);
        for(int i=0;i<all.length;i++)names[i]="Nguồn "+(i+1)+"  ·  "+Uri.parse(all[i]).getHost();
        new android.app.AlertDialog.Builder(this).setTitle(book.label(n)).setSingleChoiceItems(names,now,(d,i)->{
            d.dismiss();if(!active||last!=n)return;
            preferred=i;asked=false;headers=null;sources=book.links(n,i);attempt=0;startSource(n);
        }).show();
    }
    private void disarm(){if(timeout!=null)root.removeCallbacks(timeout);timeout=null;}
    private void arm(ExoPlayer ex,int n,long stamp){
        if(timeout!=null)return;
        timeout=()->fallback(ex,n,stamp);
        root.postDelayed(timeout,readyOnce?Tuning.STALL_MS:Tuning.START_MS);
    }
    private void fallback(ExoPlayer ex,int n,long stamp){
        root.post(()->{
            if(player!=ex||!active||isFinishing()||!switches.accepts(stamp)||ex.isPlaying())return;
            root.removeCallbacks(settled);
            if(headers==null&&sources.length>1){
                String k=scoreKey(sources[attempt]);book.p.edit().putInt(k,Core.score(6000,0,2)).putLong(k+".time",System.currentTimeMillis()).apply();
            }
            Recovery.Step step=recovery.failed(readyOnce,sources.length);
            if(step==Recovery.Step.GIVE_UP){unavailable(n);return;}
            if(dialog!=null)dialog.dismiss();
            if(step==Recovery.Step.NEXT)attempt=(attempt+1)%sources.length;
            startSource(n);
        });
    }
    private void stopPlayer(){
        root.removeCallbacks(tune);root.removeCallbacks(hide);root.removeCallbacks(settled);switches.reset();disarm();cancelHunt();
        if(player!=null&&listener!=null)player.removeListener(listener);
        listener=null;
        if(dialog!=null){dialog.dismiss();dialog=null;}
        if(info!=null){root.removeView(info);info=null;}
        if(surface!=null){surface.setPlayer(null);surface.setKeepScreenOn(false);page.removeView(surface);surface=null;}
        if(player!=null){androidx.media3.exoplayer.ExoPlayer old=player;player=null;old.release();}
    }
    private void note(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void release(){
        cancelDigits();direct=false;stopPlayer();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int k=e.getKeyCode();
        if(k>=KeyEvent.KEYCODE_0&&k<=KeyEvent.KEYCODE_9){
            if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0){
                root.removeCallbacks(pick);digits+=Integer.toString(k-KeyEvent.KEYCODE_0);
                badge("Kênh  "+digits,1200);
                if(digits.length()>=3||Integer.parseInt(digits)*10>book.size())pick.run();
                else root.postDelayed(pick,850);
            }return true;
        }
        if(k==KeyEvent.KEYCODE_LAST_CHANNEL||k==KeyEvent.KEYCODE_INFO){
            if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0){if(k==KeyEvent.KEYCODE_INFO)details();else recall();}
            return true;
        }
        if(direct&&(k==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||k==KeyEvent.KEYCODE_MEDIA_PLAY||k==KeyEvent.KEYCODE_MEDIA_PAUSE)){
            if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0&&player!=null){
                if(k==KeyEvent.KEYCODE_MEDIA_PLAY)player.play();else if(k==KeyEvent.KEYCODE_MEDIA_PAUSE)player.pause();else pauseTv();
                badge(player.getPlayWhenReady()?"Đang phát":"Tạm dừng",1600);
            }return true;
        }
        if(direct&&(k==KeyEvent.KEYCODE_CHANNEL_UP||k==KeyEvent.KEYCODE_CHANNEL_DOWN)){
            if(e.getAction()==KeyEvent.ACTION_DOWN&&(e.getRepeatCount()%3==0))surf(k==KeyEvent.KEYCODE_CHANNEL_UP?1:-1);
            return true;
        }
        if(direct&&(k==KeyEvent.KEYCODE_DPAD_LEFT||k==KeyEvent.KEYCODE_DPAD_RIGHT||k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_DPAD_DOWN)){
            if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()%3==0)surf(k==KeyEvent.KEYCODE_DPAD_RIGHT||k==KeyEvent.KEYCODE_DPAD_UP?1:-1);
            return true;
        }
        if(direct&&(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER||k==KeyEvent.KEYCODE_MENU)){
            if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)controls();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public void onBackPressed(){if(direct)guide();else finish();}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putBoolean("watch",direct);}
    @Override protected void onPause(){Remote.leave(this);cancelDigits();active=false;stopPlayer();super.onPause();}
    @Override protected void onResume(){super.onResume();Remote.enter(this);active=true;if(direct&&player==null)watch(last);}
    @Override protected void onDestroy(){root.removeCallbacks(sleepTV);if(book!=null)book.cancel();release();super.onDestroy();}
}
