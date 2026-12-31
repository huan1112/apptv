package vn.vela.tv;

import android.app.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import okhttp3.*;
import static vn.vela.tv.HayFeed.*;

final class TvHay {
    static final String ODYSSEY=ROOT+"/xem/su-thi-odyssey/full?sv=0";
    static final OkHttpClient HTTP=Guest.HTTP.newBuilder().followRedirects(false)
        .callTimeout(12,TimeUnit.SECONDS).build();
    final Browser b;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile Call current;
    private volatile int generation;
    private Dialog dialog;
    private Runnable back;
    private boolean openedWeb;
    private android.webkit.WebView probe;
    private FilmFrame frame;
    private boolean retried;
    void pauseFrame(){if(frame!=null)frame.pause();}
    void resumeFrame(){if(frame!=null)frame.resume();}
    void leftWeb(){openedWeb=false;}
    private void stopProbe(){
        android.webkit.WebView old=probe;probe=null;
        if(old!=null){old.stopLoading();old.destroy();}
    }
    TvHay(Browser owner){b=owner;}
    void cancel(){
        generation++;stopProbe();
        if(frame!=null){frame.close();frame=null;}
        Call c=current;if(c!=null)c.cancel();
        if(dialog!=null){dialog.dismiss();dialog=null;}
    }
    void close(){cancel();worker.shutdownNow();back=null;}
    private void show(AlertDialog.Builder d,Runnable up){
        cancel();
        dialog=d.setOnCancelListener(x->up.run()).show();
    }
    boolean alive(int n){return generation==n&&!b.isFinishing()&&!b.isDestroyed();}
    void post(int n,Runnable task){b.runOnUiThread(()->{if(alive(n))task.run();});}
    interface Work{void run(int n)throws Exception;}
    private void fetch(String title,String page,Runnable up,Work work){
        show(new AlertDialog.Builder(b).setTitle("Kho phim").setMessage(title)
            .setNegativeButton("Quay lại",(d,i)->{cancel();up.run();}),()->{cancel();up.run();});
        int n=generation;
        worker.submit(()->{
            try{work.run(n);}catch(Exception e){ErrorLog.add(b,"Kho phim",title+"  "+e.getClass().getSimpleName()+"  "+page);post(n,()->show(new AlertDialog.Builder(b)
                .setTitle("Chưa tải được danh sách phim").setMessage("Kiểm tra kết nối hoặc mở trực tiếp trang phim.")
                .setPositiveButton("Mở trang",(d,i)->web(page,up))
                .setNeutralButton("Thử lại",(d,i)->fetch(title,page,up,work))
                .setNegativeButton("Quay lại",(d,i)->up.run()),up));}
        });
    }
    String read(int n,String url)throws Exception{
        if(!url.startsWith(ROOT+"/")&&!url.startsWith("https://phimapi.com/phim/"))throw new java.io.IOException();
        Call call=HTTP.newCall(new Request.Builder().url(url).header("Accept-Language","vi-VN,vi;q=0.9").build());
        current=call;
        if(generation!=n)throw new CancellationException();
        try(Response r=call.execute()){
            if(!r.isSuccessful())throw new java.io.IOException();
            return Guest.text(r,2000000);
        }finally{current=null;}
    }
    void menu(){shelves(false);}
    void shelves(boolean force){
        cancel();
        HayShelf screen=new HayShelf(this,generation);
        dialog=screen.window;screen.open(force);
    }
    void search(){
        EditText q=new EditText(b);q.setSingleLine();q.setHint("Nhập tên phim");
        show(new AlertDialog.Builder(b).setTitle("Tìm phim").setView(q)
            .setPositiveButton("Tìm",(d,i)->find(q.getText().toString()))
            .setNeutralButton("Giọng nói",(d,i)->b.voice.start(b,q,this::find))
            .setNegativeButton("Quay lại",(d,i)->menu()),this::menu);
    }
    void find(String q){
        if(q.trim().isEmpty()){search();return;}
        page(ROOT+"/?view=tim-kiem&keyword="+Uri.encode(q.trim()),1);
    }
    void page(String base,int p){new Catalog(new FilmPages(base,p)).open(0);}
    private final class Catalog {
        final FilmPages pages;
        Catalog(FilmPages pages){this.pages=pages;}
        GridView grid;
        Button more;
        TextView status;
        BaseAdapter adapter;
        boolean busy,failed;
        int seq;
        void open(int focus){
            cancel();seq=generation;busy=false;
            dialog=new Dialog(b,android.R.style.Theme_Material_NoActionBar_Fullscreen);
            LinearLayout root=new LinearLayout(b);root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(Ui.INK);
            int pad=Ui.dp(b,10);root.setPadding(pad,pad,pad,pad);
            LinearLayout head=new LinearLayout(b);
            Button categories=new Button(b);Ui.card(categories,Ui.PANEL,Ui.TEXT);
            categories.setText("Danh mục");categories.setOnClickListener(v->menu());
            head.addView(categories);
            status=Ui.text(b,"",15,Ui.GOLD,Ui.MEDIUM);status.setGravity(Gravity.CENTER);
            head.addView(status,new LinearLayout.LayoutParams(0,-1,1));
            more=new Button(b);Ui.card(more,Ui.RAISED,Ui.TEXT);
            more.setOnClickListener(v->load(true));
            head.addView(more);root.addView(head);
            grid=new GridView(b);grid.setNumColumns(5);grid.setHorizontalSpacing(pad);grid.setVerticalSpacing(pad);
            grid.setPadding(pad,pad,pad,pad);grid.setClipToPadding(false);
            root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
            adapter=new BaseAdapter(){
                public int getCount(){return pages.items.size();}
                public Film getItem(int i){return pages.items.get(i);}
                public long getItemId(int i){return i;}
                public View getView(int i,View old,ViewGroup parent){
                    Film film=getItem(i);
                    Poster card=old==null?new Poster(b,164):(Poster)old;
                    card.show(film.name+"\n"+track(film.lang)+(film.year>0?" · "+film.year:""),"▶",0);
                    Art.film(card.picture,film,340,null);return card;
                }
            };
            grid.setAdapter(adapter);
            grid.setOnItemClickListener((v,r,i,id)->{
                Film f=pages.items.get(i);
                if(f.lang!=0)instant(f,()->open(i));else episodesFor(f,()->open(i));
            });
            grid.setOnItemLongClickListener((v,r,i,id)->{episodesFor(pages.items.get(i),()->open(i));return true;});
            grid.setOnScrollListener(new AbsListView.OnScrollListener(){
                public void onScrollStateChanged(AbsListView v,int state){}
                public void onScroll(AbsListView v,int first,int visible,int total){
                    if(v==grid&&visible>0&&total>0&&first+visible>=total-10&&!failed)load(false);
                }
            });
            dialog.setContentView(root);dialog.setOnCancelListener(x->menu());dialog.show();
            if(pages.items.isEmpty())load(true);
            else{update();grid.requestFocus();grid.setSelection(focus);}
        }
        void update(){
            status.setText(busy?"Đang tải trang "+(pages.loaded+1)+"…":failed?"Chưa tải được trang "+(pages.loaded+1):
                pages.items.size()+" phim   ·   "+pages.loaded+" trang"+(pages.end?"   ·   Đã hết":""));
            if(!busy&&pages.end&&pages.items.isEmpty())status.setText("Không có phim phù hợp");
            more.setText(failed?"Thử lại":pages.end?"Đã hết":"Tải thêm");
            more.setEnabled(!busy&&!pages.end);
        }
        void load(boolean jump){
            if(!alive(seq)||busy||pages.end)return;
            busy=true;failed=false;update();
            int n=seq;String url=pages.url();
            worker.submit(()->{
                try{
                    String html=read(n,url);
                    List<Film> batch=films(html);
                    if(batch.isEmpty()&&!emptyPage(html))throw new java.io.IOException();
                    int last=FilmPages.lastLink(html,pages.base);
                    post(n,()->{
                        int start=pages.items.size();
                        int added=pages.append(batch,last);
                        busy=false;update();adapter.notifyDataSetChanged();
                        if(jump&&added>0){grid.requestFocus();grid.setSelection(start);}
                    });
                }catch(Exception e){post(n,()->{busy=false;failed=true;update();});}
            });
        }
    }
    void instant(Film film,Runnable up){
        String prior=null;
        if(Quick.settings(b).getBoolean("remember",true)){
            for(History.Entry item:History.read(b)){
                Episode ep=saved(item.link);
                if(ep!=null&&ep.id.equals(film.id)){
                    if(item.pos>0)prior=ep.href;
                    break;
                }
            }
        }
        resolve(film,up,true,prior);
    }
    void episodesFor(Film film,Runnable up){resolve(film,up,false,null);}
    private void resolve(Film film,Runnable up,boolean instant,String prior){
        fetch("Đang tìm tập và đường tiếng…",film.page(),up,n->{
            List<Episode> links=episodes(read(n,film.page()),film);
            if(links.isEmpty())throw new java.io.IOException();
            Episode first=links.get(0);
            String initial="";
            try{
                initial=read(n,first.href);
                List<Episode> all=episodes(initial,film,true);
                if(!all.isEmpty()&&(all.size()>=links.size()-1||initial.contains("source-container")))links=all;
            }catch(java.io.IOException ignored){}
            String cached=initial;
            List<Episode> options=links;
            Episode selected=instant?preferred(options,prior,film.lang):null;
            post(n,()->{
                if(selected==null)choose(film,options,up);
                else series(film,options,selected,up,selected.href.equals(first.href)?cached:"");
            });
        });
    }
    private void choose(Film film,List<Episode> options,Runnable up){
        String[] labels=new String[options.size()];
        for(int i=0;i<labels.length;i++)labels[i]=options.get(i).toString();
        show(new AlertDialog.Builder(b).setTitle(film.name).setItems(labels,(d,i)->
            series(film,options,options.get(i),()->choose(film,options,up)))
            .setNeutralButton("Trang phim",(d,i)->web(film.page(),up))
            .setNegativeButton("Quay lại",(d,i)->up.run()),up);
    }
    private Episode upcoming;
    private String playingPage;
    private Runnable advanceAction;
    private void series(Film film,List<Episode> options,Episode ep,Runnable up){
        series(film,options,ep,up,"");
    }
    private void series(Film film,List<Episode> options,Episode ep,Runnable up,String html){
        upcoming=following(options,ep);
        playingPage=ep.href;
        Episode next=upcoming;
        advanceAction=next==null?null:()->series(film,options,next,up);
        play(film,ep,up,-1,options,html,"",0);
    }
    void attach(android.content.Intent intent,String page){
        if(another!=null&&retried)intent.putExtra("hayRetried",true);
        if(upcoming!=null&&playingPage.equals(page))intent.putExtra("next",upcoming.href).putExtra("nextName",upcoming.title());
    }
    boolean advance(String page){
        if(upcoming==null||!upcoming.href.equals(page)||advanceAction==null)return false;
        advanceAction.run();return true;
    }
    void open(Episode e,String title,long pos){
        upcoming=null;advanceAction=null;
        if(e.href.equals(ODYSSEY)){
            play(new Film(e.id,"Sử Thi Odyssey",null,2026,1),new Episode(e.id,e.part,e.href,"Thuyết minh",1),this::menu,pos);
        }else play(new Film(e.id,title==null?e.id.replace('-',' '):title,null,0,0),e,this::menu,pos);
    }
    private void play(Film film,Episode ep,Runnable up,long pos){
        play(film,ep,up,pos,Collections.emptyList(),"","",0);
    }
    private interface Retry {void run(long mark,int status);}
    private Retry another;
    private void play(Film film,Episode ep,Runnable up,long pos,List<Episode> known,String initial,String avoid,int status){
        retried=!avoid.isEmpty();
        String title=film.name+(ep.part.equals("full")||pos>=0?"":" · "+ep.title());
        fetch("Đang mở "+title,ep.href,up,n->{
            String html=initial;
            if(html.isEmpty())try{html=read(n,ep.href);}catch(java.io.IOException ignored){}
            List<Episode> options=html.isEmpty()?known:episodes(html,film,true);
            if(options.isEmpty())options=known;
            List<Episode> candidates=mirrors(ep,options);
            Episode chosen=candidates.get(0);
            String direct="";
            List<Episode> dynamic=new ArrayList<>();
            List<String> frames=new CopyOnWriteArrayList<>();
            long deadline=android.os.SystemClock.elapsedRealtime()+14000;
            for(Episode candidate:candidates){
                if(!alive(n))return;
                if(android.os.SystemClock.elapsedRealtime()>=deadline)break;
                String page=html;
                if(!candidate.href.equals(ep.href)){
                    try{page=read(n,candidate.href);}catch(java.io.IOException ignored){continue;}
                }
                int before=frames.size();
                String src=HayFeed.stream(page,frames);
                if(!src.isEmpty()){
                    if(!src.equals(avoid)){direct=src;break;}
                }else if(frames.size()==before)dynamic.add(candidate);
            }
            if(direct.isEmpty()&&chosen.lang!=0&&alive(n)&&android.os.SystemClock.elapsedRealtime()<deadline){
                try{
                    String data=read(n,"https://phimapi.com/phim/"+ep.id);
                    String src=avoid.isEmpty()?Core.episode(data,ep.id,ep.part,chosen.lang,film.year):
                        Core.episodeExcept(data,ep.id,ep.part,chosen.lang,film.year,avoid);
                    if(!src.equals(avoid))direct=src;
                }catch(java.io.IOException ignored){}
            }
            boolean ready=!frames.isEmpty()&&(dynamic.isEmpty()||!avoid.isEmpty());
            if(dynamic.isEmpty())dynamic.add(chosen);
            String source=direct;
            List<Episode> available=options;
            post(n,()->{
                if(available.size()>1&&upcoming==null){
                    Episode next=following(available,chosen);
                    if(next!=null){
                        playingPage=ep.href;upcoming=next;
                        advanceAction=()->series(film,available,next,up);
                    }
                }
                if(source.isEmpty()&&ready)embedded(film,ep,title,up,pos,frames,status,available.size()>1);
                else if(source.isEmpty())resolvePlayer(n,film,ep,title,up,pos,dynamic,avoid,frames,available.size()>1,status);
                else launch(source,film,ep,title,up,pos);
            });
        });
    }
    private void launch(String src,Film film,Episode ep,String title,Runnable up,long pos){
        cancel();leftWeb();back=up;
        // Keep the original episode as the history key even when a mirror served the video.
        another=(mark,status)->play(new Film(film.id,title,film.pic,film.year,film.lang),ep,up,Math.max(0,mark),Collections.emptyList(),"",src,status);
        b.hayLaunch(src,ep.href,title,pos);
    }
    private String sourceError(int status){
        if(status==404||status==410)return "Máy chủ không tìm thấy video hoặc một đoạn phim (HTTP "+status+").\n";
        if(status>=400&&status<=599)return "Máy chủ báo lỗi HTTP "+status+".\n";
        return "";
    }
    private void embedded(Film film,Episode ep,String title,Runnable up,long pos,List<String> frames,int status,boolean multiple){
        cancel();leftWeb();another=null;back=null;
        int seq=generation;
        History.Start start=mark->{
            if(!alive(seq))return;
            try{
                frame=new FilmFrame(b,frames,title,ep.href,mark,()->{
                    cancel();b.updateHome();up.run();
                },()->{
                    cancel();b.updateHome();
                    if(!multiple){
                        show(new AlertDialog.Builder(b).setTitle("Nguồn phim chưa phát được")
                            .setMessage(title+"\n"+sourceError(status)+"Trình phát nhúng cũng chưa tải được video. Chưa có nguồn khác cho tập này.")
                            .setPositiveButton("Thử lại",(d,i)->play(film,ep,up,mark))
                            .setNegativeButton("Quay lại",(d,i)->up.run()),up);
                    }else episodesFor(film,up);
                });
                frame.open();
            }catch(RuntimeException error){
                cancel();Quick.say(b,"Không mở được trình phát nhúng trên TV này");up.run();
            }
        };
        if(pos<0&&Quick.settings(b).getBoolean("remember",true)){
            for(History.Entry h:History.read(b))if(ep.href.equals(h.link)){History.ask(b,h,start);return;}
        }
        start.run(Math.max(0,pos));
    }
    // A dynamic episode can insert its player after the initial response.
    // Keep the progress dialog in front. No views, popup windows or JS bridges are exposed.
    private void resolvePlayer(int n,Film film,Episode ep,String title,Runnable up,long pos,List<Episode> dynamic,String avoid,List<String> frames,boolean multiple,int status){
        if(!alive(n))return;
        Runnable failed=()->{
            if(!alive(n))return;
            if(!frames.isEmpty()&&Updates.foreground){embedded(film,ep,title,up,pos,frames,status,multiple);return;}
            ErrorLog.add(b,"Kho phim",title+": chưa tìm thấy luồng video");
            AlertDialog.Builder message=new AlertDialog.Builder(b).setTitle("Chưa tìm thấy luồng video")
                .setMessage(title+"\n"+sourceError(status)+(multiple?"Chọn tập hoặc nguồn khác.":"Chưa có nguồn khác để chọn. Hãy thử lại sau."))
                .setNeutralButton("Thử lại",(d,i)->play(film,ep,up,pos))
                .setNegativeButton("Quay lại",(d,i)->up.run());
            if(multiple)message.setPositiveButton("Chọn nguồn",(d,i)->episodesFor(film,up));
            show(message,up);
        };
        try{
            android.webkit.WebView v=new android.webkit.WebView(b);probe=v;
            Set<String> pages=new HashSet<>();
            for(Episode e:dynamic)pages.add(e.href);
            android.webkit.WebSettings cfg=v.getSettings();
            cfg.setAllowFileAccess(false);cfg.setAllowContentAccess(false);
            cfg.setLoadsImagesAutomatically(false);cfg.setMediaPlaybackRequiresUserGesture(true);
            cfg.setJavaScriptCanOpenWindowsAutomatically(false);cfg.setJavaScriptEnabled(true);
            android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(v,false);
            v.setWebViewClient(new android.webkit.WebViewClient(){
                @Override public boolean shouldOverrideUrlLoading(android.webkit.WebView view,android.webkit.WebResourceRequest req){
                    return req.isForMainFrame()&&!pages.contains(req.getUrl().toString());
                }
                @Override public android.webkit.WebResourceResponse shouldInterceptRequest(android.webkit.WebView view,android.webkit.WebResourceRequest req){
                    String url=req.getUrl().toString();
                    if(!req.isForMainFrame()&&frames.size()<4&&!frames.contains(url)&&playerUrl(url)){
                        frames.add(url);
                        boolean external=!url.startsWith("https://player.phimapi.com/");
                        if(dynamic.size()==1&&(external||(!avoid.isEmpty()&&avoid.equals(Core.hayFrame(url)))))post(n,()->{
                            if(probe==v&&dialog!=null&&dialog.isShowing()&&Updates.foreground)embedded(film,ep,title,up,pos,frames,status,multiple);
                        });
                    }
                    if(!req.isForMainFrame()&&(url.startsWith("https://player.phimapi.com/")||url.startsWith(ROOT+"/player.php?"))){
                        String src=Core.hayFrame(url);
                        if(!src.isEmpty()&&!src.equals(avoid))post(n,()->{if(probe==v&&dialog!=null&&dialog.isShowing()&&Updates.foreground)launch(src,film,ep,title,up,pos);});
                    }
                    if(pages.contains(url)||(!req.isForMainFrame()&&url.startsWith(ROOT+"/")&&"GET".equals(req.getMethod())&&
                            (req.getUrl().getPath().endsWith(".js")||req.getUrl().getPath().startsWith("/api/"))))return null;
                    return new android.webkit.WebResourceResponse("text/plain","UTF-8",new java.io.ByteArrayInputStream(new byte[0]));
                }
            });
            v.loadUrl(dynamic.get(0).href);
            for(int i=1;i<dynamic.size();i++){
                String href=dynamic.get(i).href;
                b.getWindow().getDecorView().postDelayed(()->{
                    if(alive(n)&&probe==v&&Updates.foreground)v.loadUrl(href);
                },3500L*i);
            }
            b.getWindow().getDecorView().postDelayed(failed,Math.max(11000,3500*dynamic.size()));
        }catch(RuntimeException unavailable){failed.run();}
    }
    void web(String url,Runnable up){cancel();back=up;openedWeb=true;b.browse(url);}
    boolean inWeb(){return openedWeb;}
    boolean returning(boolean site,String pending){return returning(site,pending,0,0);}
    boolean returning(boolean site,String pending,long mark,int status){
        Retry retry=another;another=null;
        if(site&&retry!=null){retry.run(mark,status);return true;}
        leftWeb();
        Runnable fn=back;back=null;
        if(fn!=null)fn.run();
        return true;
    }
}
