package vn.vela.tv;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import android.webkit.*;
import android.widget.*;
import java.io.ByteArrayInputStream;
import java.util.concurrent.atomic.AtomicInteger;

public final class Browser extends Activity {
    private Updates updates;
    private NewDubbed latest;
    private TvHay hay;
    TvHay hay(){if(hay==null)hay=new TvHay(this);return hay;}
    private long lastBack=-5000;
    final Voice voice=new Voice();
    private void dictate(){
        voice.start(this,address,s->{address.setText(s);address.requestFocus();address.setSelection(address.length());});
    }
    private WebView web;
    private EditText address;
    private LinearLayout bar,stack,quick;
    private Button newer;
    private FrameLayout root;
    private Vista hint;
    private ScrollView home;
    private LinearLayout main,films;
    private Button homeTab,filmTab;
    private boolean onFilms;
    Shelf shelf;Lounge lounge;Watch watch;
    private Button shield,mouse;
    private Pointer pointer;
    private volatile boolean filter=true;
    private final java.util.concurrent.ConcurrentHashMap<String,Boolean> hosts=new java.util.concurrent.ConcurrentHashMap<>();
    private boolean blocked(String name){
        Boolean hit=hosts.get(name);if(hit!=null)return hit;
        if(hosts.size()>=512)hosts.clear();
        boolean block=Core.blocked(name);hosts.put(name,block);return block;
    }
    private final AtomicInteger count=new AtomicInteger();
    private View custom;
    private WebChromeClient.CustomViewCallback callback;
    private String pending,renewed;
    private boolean playing;
    private Guest guest;
    Index index; Bridge bridge;
    Guest guest(){if(guest==null)guest=new Guest(this);return guest;}
    private boolean guestLink(String url){
        if(PublicDrive.parse(url)==null)return false;
        if(guest==null)guest=new Guest(this);
        return guest.open(url);
    }
    private static final String[] ENGINES={"Google","Bing","DuckDuckGo"};
    private static final String[] QUERIES={"https://www.google.com/search?q=","https://www.bing.com/search?q=","https://duckduckgo.com/?q="};
    private int engine;
    private void options(){
        boolean page=web!=null&&web.getVisibility()==View.VISIBLE;
        java.util.LinkedHashMap<String,Runnable> items=new java.util.LinkedHashMap<>();
        if(page){
            items.put("Trang chủ",this::home);
            items.put("Tải lại",()->web.reload());
            items.put("Trang tiếp theo",()->{if(web.canGoForward()){web.requestFocus();web.goForward();}});
            items.put("Tìm trong trang",this::findInPage);
            items.put("★  Ghim hoặc mở liên kết",()->Quick.pins(this,address.getText().toString()));
            items.put("Lịch sử duyệt web",()->WebVisits.show(this));
        }
        items.put("Cập nhật",()->updates.check());
        items.put("Cài đặt",()->Menus.settings(this));
        items.put("Báo lỗi",()->Menus.errors(this));
        items.put("Hướng dẫn",this::help);
        String[] names=items.keySet().toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle(page?"Trang web":"Menu").setItems(names,(d,i)->items.get(names[i]).run()).show();
    }
    private void findInPage(){
        if(web==null)return;
        EditText input=new EditText(this);input.setHint("Nội dung trên trang");input.setSingleLine();
        new AlertDialog.Builder(this).setTitle("Tìm trong trang").setView(input).setPositiveButton("Tìm",(a,b)->{
            web.findAllAsync(input.getText().toString());
            AlertDialog nav=new AlertDialog.Builder(this).setTitle("Đang tìm…").setPositiveButton("Sau",null).setNegativeButton("Trước",null).setNeutralButton("Đóng",null).create();
            web.setFindListener((n,total,done)->{if(done)nav.setTitle(total==0?"Không tìm thấy":(n+1)+" / "+total);});
            nav.setOnDismissListener(x->{web.clearMatches();web.setFindListener(null);});nav.show();
            nav.getButton(-1).setOnClickListener(v->web.findNext(true));
            nav.getButton(-2).setOnClickListener(v->web.findNext(false));
        }).show();
    }
    String engineName(){return ENGINES[engine];}
    void chooseEngine(){
        new AlertDialog.Builder(this).setTitle("Công cụ tìm kiếm").setSingleChoiceItems(ENGINES,engine,(x,j)->{
            engine=j;getPreferences(0).edit().putInt("engine",j).apply();x.dismiss();updateHint();address.requestFocus();
        }).show();
    }
    void clearWebData(){
        WebVisits.clear(this);ensureWeb();web.clearCache(true);home();WebStorage.getInstance().deleteAllData();CookieManager.getInstance().removeAllCookies(null);
    }
    void configureUpdates(){updates.configure();}
    private void updateHint(){address.setHint("Tìm trên "+ENGINES[engine]+" hoặc nhập địa chỉ web");}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    void style(TextView v){
        StateListDrawable d=new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused},Ui.box(this,Ui.RAISED,Ui.GOLD,12));
        d.addState(new int[]{},Ui.box(this,Ui.PANEL,0,12));
        v.setTextSize(15);v.setSingleLine(true);
        if(v instanceof Button)Ui.card((Button)v,Ui.PANEL,Ui.TEXT);
        else{v.setBackground(d);v.setTextColor(Ui.TEXT);v.setPadding(dp(16),0,dp(16),0);}
    }
    private Button button(String title,Runnable action){
        Button b=new Button(this);b.setText(title);Ui.card(b,Ui.PANEL,Ui.TEXT);b.setTextSize(14);
        b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(44));p.leftMargin=dp(8);
        bar.addView(b,p);return b;
    }
    private Button nav(String title,int icon,Runnable action){
        Button b=button(title,action);
        Drawable d=getDrawable(icon).mutate();d.setBounds(0,0,dp(26),dp(26));d.setTintList(Ui.ink(Ui.GOLD));
        b.setCompoundDrawables(null,d,null,null);b.setCompoundDrawablePadding(dp(6));b.setPadding(dp(4),dp(14),dp(4),dp(10));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(74),1);p.leftMargin=quick.getChildCount()==1?0:dp(10);
        b.setLayoutParams(p);return b;
    }
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private void showTab(boolean film){
        onFilms=film;
        main.setVisibility(film?View.GONE:View.VISIBLE);films.setVisibility(film?View.VISIBLE:View.GONE);
        mark(homeTab,!film);mark(filmTab,film);home.scrollTo(0,0);
        // The list of new films is only fetched while its tab is on screen.
        if(film)latest.start();else latest.stop();
    }
    private void mark(Button tab,boolean on){Ui.card(tab,on?Ui.GOLD:Ui.PANEL,on?Ui.INK:Ui.TEXT);}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putBoolean("films",onFilms);}
    private TextView heading(LinearLayout home,String text){
        TextView t=Ui.text(this,text,13,Ui.MUTED,Ui.MEDIUM);t.setPadding(dp(20),dp(8),0,0);home.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);updates=new Updates(this);index=new Index(this);
        root=new FrameLayout(this); root.setBackgroundColor(Ui.INK); setContentView(root);
        stack=new LinearLayout(this); stack.setOrientation(LinearLayout.VERTICAL);
        root.addView(stack);
        bar=new LinearLayout(this); bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(18),dp(12),dp(18),dp(8));Ui.open(root,stack,bar); stack.addView(bar,new LinearLayout.LayoutParams(-1,-2));
        TextView brand=Ui.text(this,"VELA",19,Ui.GOLD,Ui.MEDIUM);brand.setLetterSpacing(.22f);
        brand.setPadding(dp(4),0,dp(16),0);bar.addView(brand,new LinearLayout.LayoutParams(-2,dp(44)));
        address=new EditText(this); style(address);
        address.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        engine=getPreferences(0).getInt("engine",0);updateHint(); address.setHintTextColor(Ui.MUTED);
        address.setSelectAllOnFocus(true); address.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        address.setOnEditorActionListener((v,id,e)->{
            if(id==EditorInfo.IME_ACTION_SEARCH || id==EditorInfo.IME_ACTION_DONE || id==EditorInfo.IME_ACTION_GO || (e!=null && e.getKeyCode()==KeyEvent.KEYCODE_ENTER && e.getAction()==KeyEvent.ACTION_DOWN)){
                navigate(false); return true;
            } return false;
        });
        bar.addView(address,new LinearLayout.LayoutParams(0,dp(44),1));
        Button mic=button("Mic",this::dictate);mic.setContentDescription("Nhập giọng nói tiếng Việt");
        button("Tìm",()->navigate(false));
        Vista.accent(button("▶  Phát",()->navigate(true)));
        shield=button("Chặn • Bật",()->{
            filter=!filter; shield.setText(filter?"Chặn • Bật":"Chặn • Tắt");
            if(web!=null && web.getVisibility()==View.VISIBLE && web.getUrl()!=null) web.reload();
        });
        shield.setVisibility(View.GONE);
        mouse=button(Pointer.wanted(this)?"Chuột • Bật":"Chuột • Tắt",this::toggleMouse);
        mouse.setVisibility(View.GONE);
        newer=button("",()->updates.offerNewest());
        Vista.accent(newer);newer.setVisibility(View.GONE);
        button("☰",this::options);
        TextClock clock=new TextClock(this);clock.setFormat24Hour("HH:mm");clock.setFormat12Hour("HH:mm");clock.setTextSize(17);
        clock.setTextColor(Ui.TEXT);clock.setTypeface(Ui.LIGHT);clock.setPadding(dp(16),0,dp(2),0);bar.addView(clock);
        hint=new Vista(this);
        home=new ScrollView(this);home.setVerticalScrollBarEnabled(false);home.setFillViewport(true);
        LinearLayout body=column();Ui.open(home,body);
        home.addView(body);stack.addView(home,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout saved=bar;
        // Two tabs: everyday things on the first, everything about films on the second.
        LinearLayout tabs=new LinearLayout(this);tabs.setPadding(dp(10),dp(4),dp(18),dp(2));Ui.open(tabs);body.addView(tabs,new LinearLayout.LayoutParams(-1,-2));
        bar=tabs;
        homeTab=button("Trang chủ",()->showTab(false));
        filmTab=button("Phim",()->showTab(true));
        main=column();films=column();Ui.open(main,films);
        body.addView(main,new LinearLayout.LayoutParams(-1,-2));body.addView(films,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams hero=new LinearLayout.LayoutParams(-1,dp(142));
        hero.setMargins(dp(18),dp(8),dp(18),dp(12));main.addView(hint,hero);
        quick=new LinearLayout(this);quick.setPadding(dp(18),dp(4),dp(18),dp(10));Ui.open(quick);main.addView(quick,new LinearLayout.LayoutParams(-1,-2));
        bar=quick;
        nav("Truyền hình",R.drawable.ic_tv,()->startActivity(new Intent(this,LiveTV.class)));
        nav("Tài khoản",R.drawable.ic_cloud,()->startActivity(new Intent(this,Cloud.class)));
        nav("Lịch sử",R.drawable.ic_clock,()->WebVisits.menu(this));
        nav("Đã ghim",R.drawable.ic_star,()->Quick.pins(this,address.getText().toString()));
        nav("Cài đặt",R.drawable.ic_settings,()->Menus.settings(this));
        TextView w=heading(main,"Tiếp tục xem");watch=new Watch(this);watch.label=w;main.addView(watch,new LinearLayout.LayoutParams(-1,-2));
        TextView a=heading(main,"Truyền hình và yêu thích");lounge=new Lounge(this);lounge.label=a;main.addView(lounge,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout actions=new LinearLayout(this);actions.setPadding(dp(10),dp(8),dp(18),dp(10));Ui.open(actions);films.addView(actions,new LinearLayout.LayoutParams(-1,-2));
        bar=actions;
        button("Tìm phim + TV",()->new Discover(this).ask(""));
        button("Phim Thuyết Minh",()->hay().menu());
        button("Bộ sưu tập",()->Menus.films(this));
        button("Drive gốc",this::driveOriginal);
        TextView newLabel=heading(films,"Phim Thuyết Minh  ·  Mới cập nhật");
        newLabel.setTextSize(17);newLabel.setTextColor(Ui.TEXT);
        latest=new NewDubbed(this,newLabel);films.addView(latest,new LinearLayout.LayoutParams(-1,-2));
        heading(films,"Kênh phim thuyết minh");films.addView(new Dubbed(this),new LinearLayout.LayoutParams(-1,-2));
        TextView b=heading(films,"Thư mục phim");shelf=new Shelf(this);shelf.label=b;films.addView(shelf,new LinearLayout.LayoutParams(-1,-2));
        onFilms=state!=null&&state.getBoolean("films");
        bar=saved;showTab(onFilms);
        pointer=new Pointer(this);root.addView(pointer,new FrameLayout.LayoutParams(-1,-1));
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        home();
        if(state==null){
            if(!getIntent().hasExtra("resume")&&Quick.settings(this).getBoolean("startTV",false))
                startActivity(new Intent(this,LiveTV.class).putExtra("resumeTV",true));
            else resumeFrom(getIntent());
            if(!Quick.settings(this).getBoolean("startTV",false)&&Quick.settings(this).getBoolean("discover",false)&&System.currentTimeMillis()-Quick.settings(this).getLong("scanned",0)>21600000)index.scan(false);
        }
    }
    /** A film picked in the TV home screen's "continue watching" row. Only films already in history play. */
    private void resumeFrom(Intent from){
        String link=from==null?null:from.getStringExtra("resume");
        if(link==null)return;
        for(History.Entry e:History.read(this))if(e.link.equals(link)){History.ask(this,e,pos->replay(e,pos));return;}
    }
    private void toggleMouse(){
        boolean on=!Pointer.wanted(this);Quick.settings(this).edit().putBoolean("pointer",on).apply();
        mouse.setText(on?"Chuột • Bật":"Chuột • Tắt");pointer.attach(on?web:null);
        if(web!=null)web.requestFocus();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        // Back to the address bar by pushing the cursor past the top of the page.
        if(web!=null&&custom==null&&web.getVisibility()==View.VISIBLE&&pointer.key(e,()->mouse.requestFocus()))return true;
        return super.dispatchKeyEvent(e);
    }
    private void help(){
        new AlertDialog.Builder(this).setTitle("Xem video")
             .setMessage("Chọn Mic để nói tiếng Việt. Chọn Tìm để mở kết quả web. Trong thư mục, Mic lọc tên phim.\n\nKhi ẩn thanh điều khiển, OK phát hoặc tạm dừng, ← → tua 10 giây, ↑ thông tin, ↓ tùy chọn. Menu mở tùy chọn phát.\n\nTrên trang web, phím mũi tên di chuyển con trỏ, OK để bấm, đẩy con trỏ lên quá đầu trang để về thanh địa chỉ. Nhấn Back để ẩn điều khiển trước khi thoát.")
             .setPositiveButton("Đã hiểu",null).show();
    }
    /** A quiet button beside the menu, never a dialog over what is on screen. */
    void newVersion(String version){
        if(version==null){newer.setVisibility(View.GONE);return;}
        newer.setText("⬆  Bản "+version);newer.setVisibility(View.VISIBLE);
    }
    void updateHome(){HomeRow.sync(this);hint.refresh();if(shelf.visible){lounge.refresh();watch.refresh();}}
    void driveOriginal(){
        EditText box=new EditText(this);box.setSingleLine();box.setHint("Dán liên kết tệp Google Drive");
        PublicDrive current=PublicDrive.input(address.getText().toString());
        if(current!=null&&!current.folder)box.setText(current.page());
        box.setSelectAllOnFocus(true);
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.addView(box);
        CheckBox prefer=new CheckBox(this);
        prefer.setText("Ưu tiên tài khoản Google cho các tệp Drive");
        prefer.setChecked(Quick.settings(this).getBoolean("driveAccountFirst",false));
        form.addView(prefer);
        AlertDialog chooser=new AlertDialog.Builder(this).setTitle("Drive gốc")
            .setMessage("Phát tệp gốc trong Vela. Nếu tệp cần quyền tải, chọn Tài khoản Google.")
            .setView(form).setPositiveButton("Phát gốc",null)
            .setNeutralButton("Tài khoản Google",null).setNegativeButton("Đóng",null).show();
        for(int which:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEUTRAL}){
            chooser.getButton(which).setOnClickListener(v->{
                PublicDrive f=PublicDrive.input(box.getText().toString());
                if(f==null||f.folder){box.setError("Cần link của một tệp Drive");return;}
                chooser.dismiss();address.setText(f.page());
                Quick.settings(this).edit().putBoolean("driveAccountFirst",prefer.isChecked()).apply();
                if(which==AlertDialog.BUTTON_NEUTRAL||prefer.isChecked())guest().account(f,-1);else guest().direct(f);
            });
        }
    }
    void pasteLink(){
        ClipboardManager cm=getSystemService(ClipboardManager.class);
        ClipData clip=cm==null?null:cm.getPrimaryClip();
        if(clip==null||clip.getItemCount()==0||clip.getItemAt(0).getText()==null){address.requestFocus();toast("Sao chép liên kết trước khi dán");return;}
        address.setText(clip.getItemAt(0).getText().toString().trim());address.requestFocus();
        address.setSelection(address.length());toast("Chọn Phát để xem video hoặc Tìm để mở trang");
    }
    void fromPhone(String q,boolean search){if(search)browse(QUERIES[engine]+Uri.encode(q));else openPinned(q);}
    void openPinned(String raw){address.setText(raw);navigate(false);}
    // Google's own player page, shown without the address bar.
    private boolean drivePlayer,tapped;
    private void tap(){
        if(web==null||!drivePlayer)return;
        long t=android.os.SystemClock.uptimeMillis();float x=web.getWidth()/2f,y=web.getHeight()/2f;
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
            MotionEvent e=MotionEvent.obtain(t,t+(action==MotionEvent.ACTION_UP?60:0),action,x,y,0);web.dispatchTouchEvent(e);e.recycle();
        }
    }
    private void ensureWeb(){
        if(web!=null)return;
        web=new WebView(this); stack.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND,true);
        WebSettings s=web.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setUseWideViewPort(true); s.setLoadWithOverviewMode(true);
        s.setSupportMultipleWindows(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                String h=r.getUrl().getHost();
                if(filter && !r.isForMainFrame() && h!=null && blocked(h)){
                    count.incrementAndGet();
                    return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
                } return null;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
                if(!r.isForMainFrame()) return false;
                Uri u=r.getUrl(); if(!"https".equals(u.getScheme()))return true;
                if(hay!=null&&hay.inWeb()&&(!"tvhay.buzz".equals(u.getHost())||u.getUserInfo()!=null||u.getPort()>0&&u.getPort()!=443))return true;
                PublicDrive linked=PublicDrive.parse(u.toString());
                if(!drivePlayer&&linked!=null&&!linked.folder){
                    originalFromWeb(v,linked);return true;
                }
                if(r.hasGesture()){
                    if(guestLink(u.toString()))return true;
                    String t=Core.route(u.toString());
                    if(t!=null && (t.startsWith("V")||t.startsWith("C"))){
                        play(t.substring(1),u.toString());return true;
                    }
                } return false;
            }
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail d){
                if(v==web){if(custom!=null){root.removeView(custom);custom=null;}home();toast("TV thiếu bộ nhớ nên trang web đã đóng. Hãy mở lại.");}return true;
            }
            @Override public void doUpdateVisitedHistory(WebView v,String u,boolean reload){
                PublicDrive linked=PublicDrive.parse(u);
                if(!drivePlayer&&linked!=null&&!linked.folder){originalFromWeb(v,linked);return;}
                if(v==web && u!=null && web.getVisibility()==View.VISIBLE && !address.hasFocus() && u.startsWith("https://")) address.setText(u);
            }
            @Override public void onPageFinished(WebView v,String u){
                if(v==web&&!drivePlayer&&u!=null&&u.equals(v.getUrl())&&(hay==null||!hay.inWeb()))WebVisits.save(Browser.this,u,v.getTitle());
                if(v==web&&drivePlayer&&!tapped){tapped=true;v.postDelayed(Browser.this::tap,2500);}
                if(v==web && filter) shield.setText("Chặn • "+count.get());
            }
        });
        web.setDownloadListener((u,agent,disposition,type,len)->{
            if(!u.startsWith("https://")){toast("Cần link HTTPS trực tiếp");return;}
            new AlertDialog.Builder(this).setTitle("Phát tệp trực tuyến?")
                .setMessage(Uri.parse(u).getHost()).setPositiveButton("Phát",(d,i)->play(u,u))
                .setNegativeButton("Hủy",null).show();
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onShowCustomView(View v,CustomViewCallback c){
                if(custom!=null){c.onCustomViewHidden();return;}
                custom=v;callback=c;root.addView(v,new FrameLayout.LayoutParams(-1,-1));v.requestFocus();
            }
            @Override public void onHideCustomView(){exitVideo();}
        });
    }
    private void exitVideo(){
        if(custom==null)return;
        root.removeView(custom);custom=null;callback.onCustomViewHidden();if(web!=null)web.requestFocus();
    }
    private void toast(String t){Toast.makeText(this,t,Toast.LENGTH_LONG).show();}
    void hayLaunch(String hls,String page,String name,long pos){
        home();
        if(pos>=0)launch(hls,page,name,pos);else play(hls,page,name);
    }
    private void home(){
        if(hay!=null)hay.leftWeb();
        drivePlayer=false;bar.setVisibility(View.VISIBLE);
        pointer.attach(null);mouse.setVisibility(View.GONE);
        if(web!=null){
            WebView old=web;web=null;stack.removeView(old);old.stopLoading();old.destroy();
        }
        shelf.visible=true;shelf.refresh();lounge.refresh();watch.refresh();
        home.setVisibility(View.VISIBLE);latest.start();home.scrollTo(0,0);shield.setVisibility(View.GONE);
        hint.refresh();
        address.setText("");(onFilms?filmTab:quick.getChildAt(0)).requestFocus();
    }
    private void navigate(boolean force){
        String raw=address.getText().toString().trim();
        if(raw.isEmpty())return;
        PublicDrive target=PublicDrive.input(raw);
        if(target!=null){
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(address.getWindowToken(),0);
            guestLink(target.page());return;
        }
        String t=Core.route(raw);
        if(!force && !raw.contains("://") && !raw.startsWith("//") && (!raw.matches("(?i)^[a-z][a-z0-9+.-]*:.*") || raw.startsWith("site:") || raw.startsWith("filetype:")) &&
                (raw.startsWith("site:") || raw.startsWith("filetype:") || raw.contains(" ") || !raw.contains(".") || raw.matches("[0-9]+[.][0-9]+"))){
            t="W"+QUERIES[engine]+Uri.encode(raw);
        }
        if(force && (raw.contains(" ") || !raw.contains("."))){toast("Hãy nhập link video HTTPS");return;}
        if(t==null || t.isEmpty()){toast("Vui lòng nhập link HTTPS hoặc từ khóa");return;}
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(address.getWindowToken(),0);
        String full=raw.contains("://")?raw:"https://"+raw;
        if(full.matches("(?i)https://[^?#\\s]*\\.m3u([?#].*)?")){startActivity(new Intent(this,LiveTV.class).putExtra("import",full));return;}
        HayFeed.Episode episode=HayFeed.saved(full);
        if(episode!=null){hay().open(episode,null,-1);return;}
        if(guestLink(full))return;
        String url=t.substring(1);
        if(force || !t.startsWith("W")) play(url,raw.contains("://")?raw:"https://"+raw);
        else browse(url);
    }
    private void originalFromWeb(WebView view,PublicDrive file){
        view.post(()->{
            if(view!=web||drivePlayer||playing||isFinishing()||isDestroyed())return;
            home();address.setText(file.page());guestLink(file.page());
        });
    }
    void browse(String url){
        PublicDrive f=PublicDrive.parse(url);
        if(f!=null&&!f.folder){guestLink(f.page());return;}
        showSite(url);
    }
    void preview(PublicDrive file){
        if(file!=null&&!file.folder)showSite(file.preview());
    }
    private void showSite(String url){
        if(!url.startsWith("https://"))return;
        ensureWeb();latest.stop();shelf.visible=false;home.setVisibility(View.GONE);shield.setVisibility(View.VISIBLE);web.setVisibility(View.VISIBLE);web.requestFocus();
        PublicDrive drive=PublicDrive.parse(url);
        drivePlayer=drive!=null&&!drive.folder&&url.contains("/preview");tapped=false;
        bar.setVisibility(drivePlayer?View.GONE:View.VISIBLE);web.setKeepScreenOn(drivePlayer);
        web.getSettings().setMediaPlaybackRequiresUserGesture(!drivePlayer);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,drivePlayer);
        address.setText(url);web.loadUrl(url);
        mouse.setVisibility(View.VISIBLE);pointer.attach(Pointer.wanted(this)?web:null);
    }
    void replay(History.Entry e,long pos){
        HayFeed.Episode episode=HayFeed.saved(e.link);
        if(episode!=null){hay().open(episode,e.title,pos);return;}
        if(CloudRef.parse(e.link)!=null){startActivity(new Intent(this,Cloud.class).putExtra("resume",e.link).putExtra("pos",pos));return;}
        address.setText(e.link);
        PublicDrive file=PublicDrive.parse(e.link);
        if(file!=null){
            if(guest==null)guest=new Guest(this);
            guest.replay(file,e.title,pos);return;
        }
        String route=Core.route(e.link);
        if(route!=null && !route.isEmpty())launch(route.substring(1),e.link,e.title,pos);
    }
    void play(String url,String original){play(url,original,null);}
    void play(String url,String original,String title){
        String link=History.safe(original);
        if(link!=null && Quick.settings(this).getBoolean("remember",true)){
            for(History.Entry e:History.read(this))if(link.equals(e.link)){
                History.ask(this,e,p->launch(url,original,e.title,p));return;
            }
        }
        launch(url,original,title,0);
    }
    void launch(String url,String original,String title,long pos){
        if(playing || !url.startsWith("https://"))return;
        if(web!=null&&custom==null&&PublicDrive.parse(original)!=null)home();
        playing=true;pending=original;
        Intent next=new Intent(this,Cinema.class).setData(Uri.parse(url)).putExtra("startAt",pos);
        String link=History.safe(original);
        if(link!=null)next.putExtra("historyLink",link).putExtra("historyTitle",History.name(link,title));
        if(guest!=null)guest.attach(next,original);
        if(hay!=null)hay.attach(next,original);
        if(link!=null&&link.equals(renewed)){next.putExtra("renewed",true);}
        renewed=null;
        startActivityForResult(next,7);
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==Voice.REQUEST){voice.result(this,result,data);return;}
        if(code==73){
            String link=result==RESULT_OK&&data!=null?data.getStringExtra("preview"):null;
            PublicDrive f=link==null?null:PublicDrive.parse(link);
            if(f!=null&&!f.folder)preview(f);
            else if(guest!=null)guest.returnToFolder();
            return;
        }
        if(code==7){playing=false;
            if(hay!=null&&HayFeed.saved(pending)!=null){
                if(result==RESULT_FIRST_USER+1&&data!=null&&hay.advance(data.getStringExtra("next")))return;
                hay.returning(result==RESULT_OK,pending,data==null?0:data.getLongExtra("position",0),
                    data==null?0:data.getIntExtra("sourceHttp",0));return;
            }
            if(result==RESULT_FIRST_USER+2&&data!=null&&pending!=null){
                PublicDrive f=PublicDrive.parse(pending);
                if(f!=null&&!f.folder){
                    guest().originalDenied(new PublicDrive(f.id,f.key,data.getStringExtra("title"),false),
                        data.getLongExtra("position",0),data.getStringExtra("why"));return;
                }
            }
            if(result==RESULT_FIRST_USER+1&&data!=null){
                PublicDrive n=PublicDrive.parse(data.getStringExtra("next"));
                if(n!=null){guest().next(new PublicDrive(n.id,n.key,data.getStringExtra("nextName"),false));return;}
            }
            if(result==RESULT_FIRST_USER && data!=null && pending!=null){
                PublicDrive file=PublicDrive.parse(pending);
                if(file!=null){
                    if(guest==null)guest=new Guest(this);
                    renewed=data.getBooleanExtra("autoRenew",false)?History.safe(pending):null;
                    guest.replay(file,data.getStringExtra("title"),data.getLongExtra("position",0));return;
                }
            }
            if(result==RESULT_OK && pending!=null){PublicDrive f=PublicDrive.parse(pending);if(f!=null&&!f.folder)preview(f);else browse(pending);}else if(guest!=null && PublicDrive.parse(pending)!=null)guest.returnToFolder();}
    }
    @Override public boolean onKeyDown(int k,KeyEvent e){
        if(custom==null && (k==KeyEvent.KEYCODE_SEARCH || k==KeyEvent.KEYCODE_VOICE_ASSIST)){
            if(e.getRepeatCount()==0)dictate();return true;
        }
        if(drivePlayer&&k==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE){if(e.getRepeatCount()==0)tap();return true;}
        if(k==KeyEvent.KEYCODE_MENU && custom==null&&!drivePlayer){address.requestFocus();address.selectAll();return true;}
        return super.onKeyDown(k,e);
    }
    @Override public void onBackPressed(){
        if(custom!=null)exitVideo();
        else if(hay!=null&&hay.inWeb()&&web!=null){home();hay.returning(false,null);}
        else if(drivePlayer){home();if(guest!=null)guest.returnToFolder();}
        else if(web!=null && web.getVisibility()==View.VISIBLE){
            WebBackForwardList history=web.copyBackForwardList();
            if(history.getCurrentIndex()>0 && !"about:blank".equals(history.getItemAtIndex(history.getCurrentIndex()-1).getUrl())){
                web.requestFocus();web.goBack();
            }else home();
        }else if(address.length()!=0){
            address.setText("");address.requestFocus();lastBack=-5000;
        }else if(onFilms){showTab(false);homeTab.requestFocus();
        }else{
            long now=android.os.SystemClock.elapsedRealtime();
            if(now-lastBack<2200)super.onBackPressed();
            else{lastBack=now;Quick.say(this,"Nhấn Back lần nữa để thoát");}
        }
    }
    @Override public void onTrimMemory(int level){
        super.onTrimMemory(level);
        if(level>=TRIM_MEMORY_RUNNING_LOW){hosts.clear();Art.trim();if(web!=null)web.clearCache(false);}
    }
    @Override protected void onPause(){if(hay!=null)hay.pauseFrame();latest.stop();Remote.leave(this);Updates.foreground=false;if(web!=null){web.onPause();if(playing)web.pauseTimers();}super.onPause();}
    @Override protected void onResume(){super.onResume();Remote.enter(this);Updates.foreground=true;if(hay!=null)hay.resumeFrame();latest.start();updates.resume();updateHome();if(web!=null){web.resumeTimers();web.onResume();}}
    @Override protected void onDestroy(){if(hay!=null)hay.close();if(bridge!=null)bridge.close();if(index!=null)index.close();if(updates!=null)updates.destroy();if(guest!=null)guest.destroy();if(web!=null){stack.removeView(web);web.destroy();}super.onDestroy();}
}
