package vn.vela.tv;

import android.app.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import okhttp3.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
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
    private String watch,titleToPlay;
    private long startAt;
    void leftWeb(){openedWeb=false;watch=null;}
    void loaded(android.webkit.WebView view,String url){
        if(watch==null||!watch.equals(url))return;
        int seq=generation;
        // Some pages create the player only after their own JavaScript runs.
        for(int delay:new int[]{150,850,2200,4500})view.postDelayed(()->{
            if(!alive(seq)||!openedWeb||!url.equals(watch)||!url.equals(view.getUrl()))return;
            view.evaluateJavascript("(function(){var frames=document.querySelectorAll('iframe');for(var i=0;i<frames.length;i++){var f=frames[i];if(f.getBoundingClientRect().height>100&&f.src.indexOf('https://player.phimapi.com/player/?')===0)return f.src;}return '';})()",json->{
                if(!alive(seq)||!url.equals(watch)||!url.equals(view.getUrl())||!b.hasWindowFocus())return;
                try{
                    Object value=new org.json.JSONTokener(json).nextValue();
                    if(!(value instanceof String))return;
                    String media=Core.hayFrame((String)value);
                    if(media.isEmpty())return;
                    watch=null;
                    b.hayLaunch(media,url,titleToPlay,startAt);
                }catch(org.json.JSONException ignored){}
            });
        },delay);
    }
    TvHay(Browser owner){b=owner;}
    void cancel(){
        generation++;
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
            try{work.run(n);}catch(Exception e){post(n,()->show(new AlertDialog.Builder(b)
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
                    Art.into(card.picture,film.pic,340);return card;
                }
            };
            grid.setAdapter(adapter);
            grid.setOnItemClickListener((v,r,i,id)->{
                Film f=pages.items.get(i);
                if(f.lang==1)instant(f,()->open(i));else episodesFor(f,()->open(i));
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
                    if(batch.isEmpty())throw new java.io.IOException();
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
            if(!first.part.equals("full")){
                try{
                    List<Episode> all=episodes(read(n,first.href),film);
                    if(all.size()>=links.size()-1&&!all.isEmpty())links=all;
                }catch(Exception ignored){}
            }
            List<Episode> options=links;
            Episode selected=instant?preferred(options,prior):null;
            post(n,()->{
                if(selected==null)choose(film,options,up);
                else series(film,options,selected,up);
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
        upcoming=following(options,ep);
        playingPage=ep.href;
        Episode next=upcoming;
        advanceAction=next==null?null:()->series(film,options,next,up);
        play(film,ep,up,-1);
    }
    void attach(android.content.Intent intent,String page){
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
        String title=film.name+(ep.part.equals("full")||pos>=0?"":" · "+ep.title());
        fetch("Đang mở "+title,ep.href,up,n->{
            String direct="";
            try{
                String html=read(n,ep.href);
                for(Element frame:Jsoup.parse(html).select("iframe[src]")){
                    direct=Core.hayFrame(frame.attr("src"));
                    if(!direct.isEmpty())break;
                }
            }catch(Exception ignored){}
            if(direct.isEmpty()&&ep.lang!=0&&ep.href.endsWith("?sv=0")){
                try{
                    String data=read(n,"https://phimapi.com/phim/"+ep.id);
                    direct=Core.episode(data,ep.id,ep.part,ep.lang,film.year);
                }catch(Exception ignored){}
            }
            String source=direct;
            post(n,()->{
                cancel();back=up;
                if(source.isEmpty()){
                    titleToPlay=title;startAt=pos;web(ep.href,up);watch=ep.href;return;
                }
                b.hayLaunch(source,ep.href,title,pos);
            });
        });
    }
    void web(String url,Runnable up){cancel();watch=null;back=up;openedWeb=true;b.browse(url);}
    boolean inWeb(){return openedWeb;}
    boolean returning(boolean site,String pending){
        if(site){web(pending,back==null?this::menu:back);return true;}
        leftWeb();
        Runnable fn=back;back=null;
        if(fn!=null)fn.run();
        return true;
    }
}
