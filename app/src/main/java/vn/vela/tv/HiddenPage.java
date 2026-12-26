package vn.vela.tv;
import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.webkit.*;
import android.widget.FrameLayout;
import java.io.ByteArrayInputStream;
import java.util.*;

/**
 * Reads the stream address from the broadcaster's own page. The page loads under a cover, is never
 * shown, never takes the remote, and is thrown away as soon as the address appears.
 */
final class HiddenPage {
    static final int WAIT_MS=15000;
    interface Result {void found(String url,Map<String,String> headers);void missing();}
    private final ViewGroup root;
    private final Result result;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable giveUp=this::fail;
    private FrameLayout holder;
    private WebView web;
    private volatile boolean waiting=true;
    private HiddenPage(ViewGroup root,Result result){this.root=root;this.result=result;}
    static HiddenPage open(Activity a,ViewGroup root,String page,Result result){
        HiddenPage h=new HiddenPage(root,result);h.start(a,page);return h;
    }
    private static WebResourceResponse nothing(){
        return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
    }
    private void start(Activity a,String page){
        web=new WebView(a);web.setFocusable(false);web.setFocusableInTouchMode(false);
        holder=new FrameLayout(a);holder.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        holder.addView(web,-1,-1);
        View cover=new View(a);cover.setBackgroundColor(Ui.INK);holder.addView(cover,-1,-1);
        root.addView(holder,0,new FrameLayout.LayoutParams(-1,-1));
        WebSettings s=web.getSettings();s.setAllowFileAccess(false);s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);s.setUseWideViewPort(true);s.setLoadWithOverviewMode(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        final String agent=s.getUserAgentString();
        web.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                String u=r.getUrl().toString(),host=r.getUrl().getHost(),path=r.getUrl().getPath();
                if(waiting&&"GET".equals(r.getMethod())&&Core.manifest(u)){
                    waiting=false;
                    Map<String,String> headers=new HashMap<>();headers.put("User-Agent",agent);headers.put("Referer",page);
                    for(Map.Entry<String,String> e:r.getRequestHeaders().entrySet())
                        if("Referer".equalsIgnoreCase(e.getKey()))headers.put("Referer",e.getValue());
                        else if("Origin".equalsIgnoreCase(e.getKey()))headers.put("Origin",e.getValue());
                    main.post(()->deliver(u,headers));
                    return nothing();
                }
                // Nothing is seen, so nothing should be heard: adverts and media files are left out.
                if(!r.isForMainFrame()&&(host!=null&&Core.blocked(host)||path!=null&&path.toLowerCase(Locale.ROOT).matches(".*\\.(mp4|webm|mp3|aac|m4a)")))return nothing();
                return null;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
                return !"https".equalsIgnoreCase(r.getUrl().getScheme());
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError err){
                if(r.isForMainFrame())main.post(giveUp);
            }
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail d){main.post(giveUp);return true;}
        });
        main.postDelayed(giveUp,WAIT_MS);
        web.loadUrl(page);
    }
    private void deliver(String url,Map<String,String> headers){
        if(web==null)return;
        close();result.found(url,headers);
    }
    private void fail(){
        if(web==null)return;
        close();result.missing();
    }
    void close(){
        waiting=false;main.removeCallbacks(giveUp);
        if(web==null)return;
        WebView old=web;web=null;root.removeView(holder);old.stopLoading();old.destroy();
    }
}
