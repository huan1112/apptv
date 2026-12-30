package vn.vela.tv;
import android.content.*;
import android.graphics.*;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import okhttp3.*;

/** Channel logos and film covers: small, cached on disk for a month, never blocking the screen. */
final class Art {
    private static final int DISK=60*1048576,MAX=4*1048576;
    private static final ExecutorService pool=new ThreadPoolExecutor(3,3,20,TimeUnit.SECONDS,new LinkedBlockingDeque<Runnable>(){
        // Newest request first: that is the row the viewer is looking at now.
        @Override public boolean offer(Runnable r){return offerFirst(r);}
    });
    private static final ExecutorService folders=Executors.newSingleThreadExecutor();
    private static final Set<String> missing=ConcurrentHashMap.newKeySet();
    private static final LruCache<String,Bitmap> memory=new LruCache<String,Bitmap>((int)Math.min(24<<20,Runtime.getRuntime().maxMemory()/10)){
        @Override protected int sizeOf(String k,Bitmap b){return b.getAllocationByteCount();}
    };
    private static OkHttpClient net;
    private static synchronized OkHttpClient net(Context c){
        if(net==null)net=Guest.HTTP.newBuilder().cache(new Cache(new File(c.getApplicationContext().getCacheDir(),"art"),DISK))
            .callTimeout(20,TimeUnit.SECONDS)
            .addNetworkInterceptor(chain->{
                Response r=chain.proceed(chain.request());
                return r.isSuccessful()&&r.header("Content-Type","").toLowerCase(Locale.ROOT).startsWith("image/")?r.newBuilder().removeHeader("Pragma").removeHeader("Vary").header("Cache-Control","public, max-age=2592000").build():r;
            }).build();
        return net;
    }
    private static int players;
    static synchronized void playback(boolean active){
        players=Math.max(0,players+(active?1:-1));
        if(active)memory.trimToSize(4<<20);
        else if(players==0)Art.class.notifyAll();
    }
    private static synchronized boolean canLoad(){
        while(players>0)try{Art.class.wait();}catch(InterruptedException ex){
            Thread.currentThread().interrupt();return false;
        }
        return true;
    }
    static void trim(){memory.evictAll();}
    /** Shows the picture when it is ready. `width` is the size on screen in pixels. The view is cleared first. */
    static void into(ImageView v,String url,int width){into(v,url,width,null);}
    static void into(ImageView v,String url,int width,Runnable shown){
        v.animate().cancel();v.setAlpha(1f);v.setTag(url);
        if(url==null){v.setImageDrawable(null);return;}
        Bitmap hit=memory.get(url);v.setImageBitmap(hit);if(hit!=null&&shown!=null)shown.run();
        if(hit!=null||missing.contains(url))return;
        Context c=v.getContext().getApplicationContext();
        pool.execute(()->{
            if(!canLoad()||!url.equals(v.getTag()))return;
            Bitmap b=memory.get(url);if(b==null)b=load(c,url,width);
            if(b==null)return;
            memory.put(url,b);Bitmap ready=b;
            v.post(()->{if(url.equals(v.getTag())){v.setImageBitmap(ready);if(shown!=null)shown.run();v.setAlpha(0f);v.animate().alpha(1).setDuration(160).start();}});
        });
    }
    private static Bitmap load(Context c,String url,int width){
        try(Response r=net(c).newCall(new Request.Builder().url(url).header("Accept","image/webp,image/jpeg,image/png,image/*;q=0.8,*/*;q=0.5").build()).execute()){
            if(!r.isSuccessful())return null;
            byte[] d=Guest.data(r,MAX);
            BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(d,0,d.length,o);
            if(o.outWidth<=0||o.outHeight<=0)return null;
            int n=1;while(o.outWidth/(n*2)>=Math.max(1,width)||o.outHeight/n>1024)n*=2;
            o.inJustDecodeBounds=false;o.inSampleSize=n;
            if("image/jpeg".equals(o.outMimeType))o.inPreferredConfig=Bitmap.Config.RGB_565;
            return BitmapFactory.decodeByteArray(d,0,d.length,o);
        }catch(IOException|RuntimeException|OutOfMemoryError e){return null;}
    }
    /** Google's own preview frame of a shared file. */
    private static String frame(String id,String key){return "https://drive.google.com/thumbnail?id="+id+"&sz=w480"+(key.isEmpty()?"":"&resourcekey="+key);}
    /** A file shows its own frame, a folder the frame of its first film. */
    static void cover(ImageView v,PublicDrive f,Index index){
        whenVisible(v,()->visibleCover(v,f,index));
    }
    private static void whenVisible(ImageView v,Runnable task){
        // Delay the network task until this poster is visible. Recycled rows
        // invalidate pending work by changing the tag.
        Object ticket=new Object();
        v.setTag(ticket);v.setImageDrawable(null);
        v.post(new Runnable(){
            public void run(){
                if(v.getTag()!=ticket||!v.isAttachedToWindow())return;
                if(v.getGlobalVisibleRect(new Rect())){task.run();return;}
                android.view.ViewTreeObserver tree=v.getViewTreeObserver();
                if(!tree.isAlive())return;
                tree.addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener(){
                    public boolean onPreDraw(){
                        boolean active=v.getTag()==ticket&&v.isAttachedToWindow();
                        if(active&&!v.getGlobalVisibleRect(new Rect()))return true;
                        if(tree.isAlive())tree.removeOnPreDrawListener(this);
                        if(active)v.post(()->{if(v.getTag()==ticket)task.run();});
                        return true;
                    }
                });
            }
        });
    }
    private static final LruCache<String,Long> misses=new LruCache<>(128);
    static void film(ImageView v,HayFeed.Film f,int width,Runnable shown){
        whenVisible(v,()->{
            Object ticket=v.getTag();
            Context c=v.getContext().getApplicationContext();
            pool.execute(()->{
                if(!canLoad()||ticket!=v.getTag())return;
                SharedPreferences covers=c.getSharedPreferences("film-art",0);
                String cached=covers.getString(f.id,"");
                String main=f.pic==null||f.pic.isEmpty()?cached:f.pic;
                String key=f.id+"|"+main;
                Long last=misses.get(key);
                if(last!=null&&android.os.SystemClock.elapsedRealtime()-last<90000)return;
                String url=main;
                Bitmap image=thumbnail(c,url,width);
                if(image==null&&!cached.equals(main)){
                    url=cached;image=thumbnail(c,url,width);
                }
                if(image==null&&ticket==v.getTag()&&canLoad()){
                    // Only fetch metadata for a visible card with missing/broken artwork.
                    try(Response r=TvHay.HTTP.newCall(new Request.Builder().url(f.page()).build()).execute()){
                        if(r.isSuccessful())url=HayFeed.detailPicture(Guest.text(r,1500000),main);
                        else url=null;
                    }catch(IOException|RuntimeException ignored){url=null;}
                    if(url!=null&&!url.equals(cached)&&ticket==v.getTag()&&canLoad())image=thumbnail(c,url,width);
                }
                if(image==null){if(ticket==v.getTag())misses.put(key,android.os.SystemClock.elapsedRealtime());return;}
                if(!cached.equals(url)){
                    SharedPreferences.Editor change=covers.edit();
                    if(cached.isEmpty()){
                        Map<String,?> all=covers.getAll();
                        if(all.size()>=300)change.remove(all.keySet().iterator().next());
                    }
                    change.putString(f.id,url).apply();
                }
                Bitmap ready=image;
                v.post(()->{
                    if(ticket!=v.getTag())return;
                    v.setImageBitmap(ready);
                    if(shown!=null)shown.run();
                });
            });
        });
    }
    private static Bitmap thumbnail(Context c,String url,int width){
        if(url==null||url.isEmpty())return null;
        Bitmap hit=memory.get(url);
        if(hit!=null)return hit;
        Bitmap image=load(c,url,width);
        if(image!=null)memory.put(url,image);
        return image;
    }
    static void visibleCover(ImageView v,PublicDrive f,Index index){
        if(!f.folder){into(v,frame(f.id,f.key),480);return;}
        into(v,null,0);String mark="folder:"+f.id;v.setTag(mark);
        SharedPreferences known=v.getContext().getSharedPreferences("covers",0);
        String saved=known.getString(f.id,null);
        if(saved!=null){into(v,saved,480);return;}
        if(missing.contains(mark))return;
        folders.execute(()->{
            if(!canLoad()||!mark.equals(v.getTag()))return;
            PublicDrive film=null;
            try{film=first(f,index);}catch(Exception offline){return;}
            if(film==null){missing.add(mark);return;}
            String url=frame(film.id,film.key);known.edit().putString(f.id,url).apply();
            v.post(()->{if(mark.equals(v.getTag()))into(v,url,480);});
        });
    }
    private static PublicDrive first(PublicDrive dir,Index index)throws IOException{
        for(int depth=0;depth<3;depth++){
            List<PublicDrive> rows=index.cached(dir);
            if(rows.isEmpty())rows=DriveList.fetch(Guest.HTTP,dir,c->c.timeout().timeout(15,TimeUnit.SECONDS));
            PublicDrive next=null;
            for(PublicDrive f:rows){if(!f.folder)return f;if(next==null)next=f;}
            if(next==null)return null;dir=next;
        }
        return null;
    }
    private static Map<String,String> logos;
    /** Address of a channel logo by its public id ("VTV1.vn") or by name. */
    static synchronized String logo(Context c,String id,String name){
        if(logos==null){
            logos=new HashMap<>();
            try(BufferedReader in=new BufferedReader(new InputStreamReader(c.getAssets().open("logos.txt"),java.nio.charset.StandardCharsets.UTF_8))){
                for(String s;(s=in.readLine())!=null;){
                    int t=s.indexOf('\t');if(t<0)continue;
                    String k=s.substring(0,t),u=s.substring(t+1);logos.put(k,u);
                    if(k.endsWith(".vn"))logos.putIfAbsent(TvBook.canon(k.substring(0,k.length()-3)),u);
                }
            }catch(IOException ignored){}
        }
        String u=logos.get(id.split("@")[0]);
        return u!=null?u:logos.get(TvBook.canon(name));
    }
}
