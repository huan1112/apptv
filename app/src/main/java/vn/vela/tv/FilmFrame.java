package vn.vela.tv;

import android.app.Dialog;
import android.graphics.Color;
import android.os.SystemClock;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.util.*;
import org.json.JSONArray;

/** Last resort for a public player without a working direct media URL.
 * No catalog page, external navigation, file access, JS bridge or popups. */
final class FilmFrame {
    private final Browser owner;
    private final List<String> frames;
    private final String title,link;
    private final Runnable leave,choose;
    private final Dialog dialog;
    private final FrameLayout content;
    private final TextView note;
    private WebView view;
    private long pos,duration,opened,first,seekStart,seekTime;
    private int index;
    private boolean closed,paused,started,ended,moved,played;
    private final Runnable tick=this::measure;
    private final Runnable hide=()->hideNote();
    private static final String VIDEO="var v=document.querySelector('video');if(!v)return null;";
    FilmFrame(Browser b,List<String> urls,String name,String page,long mark,Runnable exit,Runnable select){
        owner=b;frames=new ArrayList<>(urls);title=name;link=page;pos=mark;leave=exit;choose=select;
        dialog=new Dialog(b,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        content=new FrameLayout(b);content.setBackgroundColor(Color.BLACK);
        note=Ui.text(b,"",16,Ui.TEXT,Ui.MEDIUM);note.setBackgroundColor(0xe0101622);
        int p=Ui.dp(b,14);note.setPadding(p,p,p,p);
        content.addView(note,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL));
        dialog.setContentView(content);
        dialog.setOnCancelListener(d->leave.run());
        dialog.setOnKeyListener((d,k,e)->key(k,e));
    }
    void open(){
        dialog.show();dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Art.playback(true);started=true;
        next();
    }
    private void status(String message){
        note.removeCallbacks(hide);note.setText(message);note.setVisibility(View.VISIBLE);
        note.postDelayed(hide,4800);
    }
    private void hideNote(){note.setVisibility(View.GONE);}
    private void dispose(){
        content.removeCallbacks(tick);
        WebView old=view;view=null;
        if(old!=null){content.removeView(old);old.stopLoading();old.destroy();}
    }
    private void next(){
        if(closed)return;
        dispose();
        if(index>=frames.size()){
            if(!played)ErrorLog.add(owner,"Kho phim",title+" · Trình phát nhúng chưa mở được video");
            choose.run();return;
        }
        String src=frames.get(index++);
        if(!HayFeed.playerUrl(src)){next();return;}
        WebView w=new WebView(owner);view=w;w.setBackgroundColor(Color.BLACK);
        WebSettings s=w.getSettings();
        s.setAllowFileAccess(false);s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setJavaScriptCanOpenWindowsAutomatically(false);s.setSupportMultipleWindows(true);
        s.setJavaScriptEnabled(true);s.setMediaPlaybackRequiresUserGesture(false);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w,false);
        w.setDownloadListener((a,b,c,d,e)->{});
        w.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){
                return req.isForMainFrame()||!"https".equals(req.getUrl().getScheme());
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                android.net.Uri u=req.getUrl();
                if("https".equals(u.getScheme())&&u.getHost()!=null&&
                    (req.isForMainFrame()?src.equals(u.toString()):!Core.blocked(u.getHost())))return null;
                return new WebResourceResponse("text/plain","UTF-8",new java.io.ByteArrayInputStream(new byte[0]));
            }
            @Override public void onPageFinished(WebView v,String url){
                if(view==v&&!src.equals(url))content.post(()->{if(view==v)next();});
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest req,WebResourceError error){
                if(req.isForMainFrame())content.post(()->{if(view==v)next();});
            }
            @Override public void onReceivedHttpError(WebView v,WebResourceRequest req,WebResourceResponse r){
                if(req.isForMainFrame())content.post(()->{if(view==v)next();});
            }
        });
        content.addView(w,0,new FrameLayout.LayoutParams(-1,-1));w.requestFocus();
        status(title+"   ·   Nguồn nhúng "+index+"/"+frames.size()+(frames.size()>1?"   ·   ↓ Đổi nguồn":"   ·   OK để phát"));
        opened=SystemClock.elapsedRealtime();first=seekStart=seekTime=0;moved=false;
        w.loadUrl(src);content.postDelayed(tick,900);
    }
    private void command(String code){
        if(view!=null)view.evaluateJavascript("(function(){"+VIDEO+code+"})()",null);
    }
    private void measure(){
        WebView w=view;
        if(w==null||paused||closed)return;
        long elapsed=SystemClock.elapsedRealtime()-opened;
        if(first==0&&elapsed>20000){next();return;}
        if(first==0)command("if(v.paused&&!v.ended)v.play().catch(function(){});");
        w.evaluateJavascript("(function(){"+VIDEO+
            "return [v.videoWidth,v.readyState,v.currentTime*1000,v.duration*1000,v.ended,v.seeking];})()",json->{
            if(w!=view||closed||paused)return;
            try{
                JSONArray a=new JSONArray(json);
                if(a.optInt(0)<=0||a.optInt(1)<2)return;
                long now=a.optLong(2,0);
                if(first==0){
                    if(now<=0)return;
                    played=true;first=Math.max(1,SystemClock.elapsedRealtime()-opened);
                    duration=a.optLong(3,0);
                    status("OK  Phát / Dừng   ·   ← →  Tua 10 giây"+(frames.size()>1?"   ·   ↓  Đổi nguồn":""));
                    if(pos>1000&&duration>pos){command("v.currentTime="+(pos/1000.0)+";");return;}
                }
                if(a.optBoolean(5))return;
                if(moved&&seekStart>0&&Math.abs(now-pos)>3000&&SystemClock.elapsedRealtime()-seekStart<3000){
                    seekTime=SystemClock.elapsedRealtime()-seekStart;seekStart=0;moved=false;
                }
                if(moved&&SystemClock.elapsedRealtime()-seekStart>=3000)moved=false;
                pos=now;duration=a.optLong(3,duration);ended=a.optBoolean(4);
                if(ended)leave.run();
            }catch(org.json.JSONException ignored){}
        });
        content.postDelayed(tick,first==0||moved?500:1800);
    }
    private boolean key(int k,KeyEvent e){
        if(k==KeyEvent.KEYCODE_BACK)return false;
        boolean press=e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0;
        switch(k){
            case KeyEvent.KEYCODE_DPAD_DOWN:case KeyEvent.KEYCODE_MENU:
                if(press){
                    if(frames.size()>1){index%=frames.size();next();}
                    else status("Chỉ có một trình phát nhúng cho tập này");
                }
                return true;
            case KeyEvent.KEYCODE_INFO:case KeyEvent.KEYCODE_DPAD_UP:
                if(press)status(title+"   ·   Nguồn phát nhúng "+index+"/"+frames.size()+
                    "\nKhung đầu "+(first==0?"đang chờ":first+" ms")+"   ·   Tua gần nhất  "+(seekTime==0?"—":seekTime+" ms")+
                    "\n"+Quick.clock(pos)+" / "+Quick.clock(duration));
                return true;
            case KeyEvent.KEYCODE_ENTER:case KeyEvent.KEYCODE_DPAD_CENTER:case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if(first==0)return false;
                if(press)command("if(v.paused)v.play();else v.pause();");return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:case KeyEvent.KEYCODE_MEDIA_REWIND:
            case KeyEvent.KEYCODE_DPAD_RIGHT:case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                if(press&&first>0){
                    int step=k==KeyEvent.KEYCODE_DPAD_LEFT||k==KeyEvent.KEYCODE_MEDIA_REWIND?-10:10;
                    seekStart=SystemClock.elapsedRealtime();moved=true;
                    command("v.currentTime=Math.max(0,v.currentTime+("+step+"));");
                    status(step>0?"+10 giây":"−10 giây");
                }
                return true;
            default:return false;
        }
    }
    private void save(){if(played)History.save(owner,link,title,pos,duration,ended);}
    void pause(){
        if(view!=null){paused=true;save();content.removeCallbacks(tick);command("v.pause();");view.onPause();}
    }
    void resume(){
        if(view!=null&&paused){paused=false;view.onResume();opened=SystemClock.elapsedRealtime();content.post(tick);}
    }
    void close(){
        if(closed)return;
        closed=true;save();note.removeCallbacks(hide);dispose();dialog.dismiss();
        if(started)Art.playback(false);
    }
}
