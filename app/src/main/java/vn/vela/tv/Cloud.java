package vn.vela.tv;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.google.android.gms.auth.api.identity.*;
import com.google.android.gms.common.api.Scope;
import org.json.*;
import okhttp3.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

public final class Cloud extends Activity {
    private static final String G="https://www.googleapis.com/drive/v3/files";
    private static final String M="https://graph.microsoft.com/v1.0/me/drive";
    private static final String LOGIN="https://login.microsoftonline.com/common/oauth2/v2.0/";
    private static final String SCOPE="https://www.googleapis.com/auth/drive.readonly";
    static final OkHttpClient NET=new OkHttpClient.Builder().followSslRedirects(false)
        .connectTimeout(12,TimeUnit.SECONDS).readTimeout(30,TimeUnit.SECONDS).build();
    private static final OkHttpClient API=NET.newBuilder().followRedirects(false).build();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Future<?> job;
    private volatile int generation;
    private TextView status;
    private EditText query;
    private ListView results;
    private LinearLayout top;
    private boolean google=true;
    private String token;
    private final ArrayList<Item> movies=new ArrayList<>();
    private static final String DIR="application/vnd.google-apps.folder";
    private static final int CAP=5000;
    /** One level of the tree. An empty id is the start screen of the service. */
    private static final class Place {
        final String title,id,find;int row;
        Place(String t,String i,String q){title=t;id=i;find=q;}
    }
    private final ArrayDeque<Place> trail=new ArrayDeque<>();
    private static final class Item {
        final String title,url,id;
        final long size;
        final boolean folder;
        Item(String n,String u,long b,boolean f,String i){title=n;url=u;size=b;folder=f;id=i;}
        public String toString(){return (folder?"▸  ":"▶  ")+title+(size>0?"    •    "+String.format(Locale.US,"%.1f MB",size/1e6):"");}
    }
    // Credentials stay in this process. Only the exact selected resource gets the bearer header.
    private static volatile Session active;
    private static final class Session {
        final String url,resource;volatile String token;
        Session(String u,String t,String key){url=u;token=t;resource=key;}
    }
    static Request authorize(Request request)throws IOException{
        Session s=active;
        if(s==null || !request.url().toString().equals(s.url))throw new IOException("Session expired");
        Request.Builder b=request.newBuilder().header("Authorization","Bearer "+s.token);
        if(!s.resource.isEmpty())b.header(RESOURCE,s.resource);
        return b.build();
    }
    private static volatile Context app;
    private static synchronized boolean renew(String used){
        Session s=active;if(s==null||app==null||!s.url.startsWith(G))return false;
        if(!("Bearer "+s.token).equals(used))return true;
        try{
            AuthorizationResult r=com.google.android.gms.tasks.Tasks.await(Identity.getAuthorizationClient(app).authorize(ask()),12,TimeUnit.SECONDS);
            String t=r.getAccessToken();if(r.hasResolution()||t==null||t.equals(s.token))return false;
            s.token=t;return true;
        }catch(Exception e){return false;}
    }
    private static volatile android.accounts.Account preferredAccount;
    private static AuthorizationRequest ask(){
        AuthorizationRequest.Builder request=AuthorizationRequest.builder().setRequestedScopes(Collections.singletonList(new Scope(SCOPE)));
        if(preferredAccount!=null)request.setAccount(preferredAccount);
        return request.build();
    }
    private static final String RESOURCE="X-Goog-Drive-Resource-Keys";
    static final OkHttpClient STREAM=NET.newBuilder().addNetworkInterceptor(chain->{
        Request r=chain.request();
        if(!r.url().isHttps()||!r.url().host().equals("www.googleapis.com")||r.url().port()!=443)
            r=r.newBuilder().removeHeader(RESOURCE).build();
        return chain.proceed(r);
    }).addInterceptor(chain->{
        Request req=authorize(chain.request());
        Response r=chain.proceed(req);
        // Google tokens last about an hour, shorter than many films.
        if(r.code()==401&&renew(req.header("Authorization"))){r.close();r=chain.proceed(authorize(chain.request()));}
        if(r.header("Content-Type","").toLowerCase(Locale.ROOT).contains("text/html")){
            r.close();throw new IOException("No original media");
        }
        return r;
    }).build();
    private void button(String title,Runnable fn){
        Button b=new Button(this);b.setAllCaps(false);b.setText(title);Ui.card(b,Ui.PANEL,Ui.TEXT);b.setTextSize(15);
        b.setOnClickListener(v->fn.run());LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,Ui.dp(this,44));p.rightMargin=Ui.dp(this,8);top.addView(b,p);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);app=getApplicationContext();
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        int p=(int)(20*getResources().getDisplayMetrics().density);
        body.setPadding(p,p,p,p);body.setBackgroundColor(Ui.INK);setContentView(body);
        top=new LinearLayout(this);body.addView(top);
        button("Google Drive",this::loginGoogle);
        button("Đổi Google",()->{
            try{startActivityForResult(android.accounts.AccountManager.newChooseAccountIntent(null,null,new String[]{"com.google"},null,null,null,null),42);}
            catch(RuntimeException unavailable){Quick.say(this,"TV không hỗ trợ chọn tài khoản. Hãy dùng Cài đặt hệ thống.");}
        });button("OneDrive",this::loginMicrosoft);
        button("Cấu hình",this::settings);button("Ngắt phiên",()->{reset();Quick.settings(this).edit().remove("driveAccountFirst").apply();preferredAccount=null;getPreferences(0).edit().remove("google").apply();status.setText("Đã xóa phiên trong ứng dụng");});
        status=new TextView(this);status.setTextColor(Ui.GOLD);status.setTextSize(17);
        status.setText("Chọn Cấu hình khi dùng lần đầu. Chỉ yêu cầu quyền đọc tệp.");
        body.addView(status);
        top=new LinearLayout(this);body.addView(top);
        query=new EditText(this);query.setHint("Tìm phim, để trống để xem thư mục");query.setSingleLine();
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        query.setOnEditorActionListener((v,i,e)->{find();return true;});
        top.addView(query,new LinearLayout.LayoutParams(0,-2,1));
        button("Tìm",this::find);button("Lên một cấp",()->{if(!up())status.setText("Đang ở thư mục gốc");});
        results=new ListView(this);body.addView(results,new LinearLayout.LayoutParams(-1,0,1));
        results.setOnItemClickListener((v,row,index,id)->{
            Item file=movies.get(index);
            if(!trail.isEmpty())trail.peek().row=index;
            if(file.folder){enter(new Place(file.title,file.url,null));return;}
            open(file);
        });
        // Opened from "continue watching": sign in, then play that one film.
        CloudRef ref=state==null?CloudRef.parse(getIntent().getStringExtra("resume")):null;
        if(ref!=null){
            pending=ref;resumed=true;
            if(ref.google)loginGoogle();else loginMicrosoft();
        }
    }
    private CloudRef pending;
    private boolean resumed;
    private static String media(boolean g,String id){
        return g?G+"/"+Uri.encode(id)+"?alt=media&supportsAllDrives=true":M+"/items/"+Uri.encode(id)+"/content";
    }
    /** Ask where to start when this film was watched before. */
    private void open(Item file){
        String link=CloudRef.link(google,file.id);
        if(link!=null&&Quick.settings(this).getBoolean("remember",true))
            for(History.Entry e:History.read(this))if(link.equals(e.link)){
                History.ask(this,e,pos->play(file,pos));return;
            }
        play(file,0);
    }
    private void play(Item file,long pos){play(file,pos,null);}
    private void play(Item file,long pos,PublicDrive shared){
        if(token==null)return;
        active=new Session(HttpUrl.get(file.url).toString(),token,shared==null?"":shared.resourceHeader());
        Intent next=new Intent(this,Cinema.class).setData(Uri.parse(file.url))
            .putExtra("cloud",true).putExtra("bytes",file.size).putExtra("startAt",pos);
        String link=shared==null?CloudRef.link(google,file.id):shared.page();
        if(link!=null)next.putExtra("historyLink",link).putExtra("historyTitle",file.title);
        startActivityForResult(next,41);
    }
    private void signedIn(){
        CloudRef ref=pending;
        if(ref==null||ref.google!=google){pending=null;resumed=false;home();return;}
        pending=null;
        String access=token;int seq=generation;long pos=getIntent().getLongExtra("pos",0);
        PublicDrive shared=ref.google?PublicDrive.shared(getIntent().getStringExtra("shared"),ref.id):null;
        status.setText("Đang mở tệp gốc…");
        job=worker.submit(()->{
            try{
                String about=ref.google?G+"/"+Uri.encode(ref.id)+"?fields=name,size,capabilities(canDownload)&supportsAllDrives=true":M+"/items/"+Uri.encode(ref.id)+"?$select=name,size";
                Request.Builder metadata=new Request.Builder().url(about).header("Authorization","Bearer "+access);
                if(shared!=null&&!shared.key.isEmpty())metadata.header(RESOURCE,shared.resourceHeader());
                JSONObject f=request(metadata.build());
                JSONObject caps=f.optJSONObject("capabilities");
                if(ref.google&&caps!=null&&!caps.optBoolean("canDownload",true)){
                    ui(seq,()->denied(shared,"Tài khoản này không có quyền tải tệp gốc."));return;
                }
                Item item=new Item(f.getString("name"),media(ref.google,ref.id),f.optLong("size",0),false,ref.id);
                ui(seq,()->{
                    if(shared!=null&&pos<0&&Quick.settings(this).getBoolean("remember",true)){
                        for(History.Entry e:History.read(this))if(shared.page().equals(e.link)){
                            History.ask(this,e,p->play(item,p,shared));return;
                        }
                    }
                    play(item,Math.max(0L,pos),shared);
                });
            }catch(Exception e){
                String msg="HTTP 403".equals(e.getMessage())?"Drive từ chối đọc thông tin tệp (403). Kiểm tra quyền tài khoản và cấu hình Drive API.":
                    "HTTP 404".equals(e.getMessage())?"Tài khoản chưa thấy tệp này hoặc tệp đã bị xóa (404).":
                    "HTTP 429".equals(e.getMessage())?"Drive giới hạn tần suất yêu cầu (429). Hãy thử lại sau.":
                    "Không lấy được thông tin tệp. Kiểm tra mạng, tài khoản và quyền xem.";
                ui(seq,()->denied(shared,msg));
            }
        });
    }
    private void denied(PublicDrive shared,String message){
        if(shared==null){resumed=false;home();Quick.say(this,message);return;}
        new AlertDialog.Builder(this).setTitle("Chưa mở được bản gốc").setMessage(message)
            .setPositiveButton("Trở về",(d,i)->finish())
            .setNegativeButton(Quick.settings(this).getBoolean("strict",false)?"Đóng":"Xem trước",(d,i)->{if(!Quick.settings(this).getBoolean("strict",false))setResult(RESULT_OK,new Intent().putExtra("preview",shared.page()));finish();})
            .setOnCancelListener(d->finish()).show();
    }
    @Override protected void onStart(){
        super.onStart();
        // Permission was already given on this TV, reconnect without another tap.
        if(!resumed&&token==null&&job==null&&getPreferences(0).getBoolean("google",false))loginGoogle();
    }
    private void settings(){
        EditText id=new EditText(this);id.setHint("Microsoft Application (client) ID");id.setSingleLine();
        id.setText(getPreferences(0).getString("id",""));
        new AlertDialog.Builder(this).setTitle("Kết nối tài khoản").setView(id)
            .setMessage("Google Cloud • Bật Drive API, thêm tài khoản thử và tạo OAuth Android cho vn.vela.tv. SHA-1 của bản cài này\n"+fingerprint()+"\n\nMicrosoft Entra • Bật public client và quyền Files.Read. Nhập Client ID công khai, không nhập mật khẩu.")
            .setPositiveButton("Lưu",(d,i)->{
                String s=id.getText().toString().trim();
                if(!s.isEmpty()&&!s.matches("(?i)[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}")){status.setText("Client ID phải là UUID");return;}
                getPreferences(0).edit().putString("id",s).apply();reset();status.setText("Đã lưu cấu hình. Chọn dịch vụ để kết nối.");
            }).setNegativeButton("Đóng",null).show();
    }
    private String fingerprint(){
        try{
            byte[] cert=getPackageManager().getPackageInfo(getPackageName(),android.content.pm.PackageManager.GET_SIGNATURES).signatures[0].toByteArray();
            StringBuilder b=new StringBuilder();
            for(byte v:java.security.MessageDigest.getInstance("SHA-1").digest(cert)){
                if(b.length()>0)b.append(':');b.append(String.format(Locale.ROOT,"%02X",v&255));
            }return b.toString();
        }catch(Exception e){return "Xem README";}
    }
    private void reset(){
        generation++;if(job!=null)job.cancel(true);token=null;active=null;movies.clear();trail.clear();
        results.setAdapter(null);
    }
    private void loginGoogle(){
        reset();google=true;status.setText("Đang yêu cầu quyền đọc Google Drive…");
        authorizeGoogle(generation);
    }
    private void authorizeGoogle(int seq){
        try{
            Identity.getAuthorizationClient(this).authorize(ask())
                .addOnSuccessListener(r->{if(seq==generation)handleGoogle(r);})
                .addOnFailureListener(e->{if(seq==generation)googleError(e);});
        }catch(RuntimeException|LinkageError e){googleError(e);}
    }
    private void googleError(){googleError(null);}
    /** The number from Google tells a setup mistake from a refusal, so it stays on screen. */
    private void googleError(Throwable e){
        int code=e instanceof com.google.android.gms.common.api.ApiException?((com.google.android.gms.common.api.ApiException)e).getStatusCode():0;
        status.setText((code==10?"Google không nhận bản cài này: kiểm tra tên gói vn.vela.tv và SHA-1 trong Cấu hình."
            :"Chưa cấp được quyền. Kiểm tra Google Play Services, tài khoản thử, Drive API và SHA-1 trong Cấu hình.")
            +(code==0?"":"  (mã "+code+")")+"  •  Vela TV "+Guest.version(this));
        ErrorLog.add(this,"Tài khoản Google",status.getText().toString());
    }
    private void handleGoogle(AuthorizationResult r){
        if(r.hasResolution()){
            try{startIntentSenderForResult(r.getPendingIntent().getIntentSender(),40,null,0,0,0);}
            catch(Exception e){googleError(e);}
        }else if(r.getAccessToken()!=null && r.getGrantedScopes().contains(SCOPE)){
            token=r.getAccessToken();getPreferences(0).edit().putBoolean("google",true).apply();
            if(trail.isEmpty())signedIn();else open(trail.peek());
        }else googleError();
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==42){
            if(result==RESULT_OK&&data!=null){
                String name=data.getStringExtra(android.accounts.AccountManager.KEY_ACCOUNT_NAME);
                if(name!=null&&!name.isEmpty()){preferredAccount=new android.accounts.Account(name,"com.google");loginGoogle();}
            }
            return;
        }
        if(code==41){active=null;if(resumed)finish();return;}
        if(code==40 && google){
            try{
                if(result!=RESULT_OK||data==null){googleError();return;}
                handleGoogle(Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data));
            }catch(Exception e){googleError(e);}
        }
    }
    private JSONObject request(Request req)throws Exception{
        try(Response r=API.newCall(req).execute()){
            if(!r.isSuccessful() && r.code()!=400)throw new IOException("HTTP "+r.code());
            return new JSONObject(r.body().string());
        }
    }
    private void ui(int seq,Runnable action){runOnUiThread(()->{if(seq==generation&&!isFinishing())action.run();});}
    private void loginMicrosoft(){
        String id=getPreferences(0).getString("id","");
        if(id.isEmpty()){settings();return;}
        reset();google=false;int seq=generation;status.setText("Đang lấy mã đăng nhập…");
        job=worker.submit(()->{
            try{
                JSONObject device=request(new Request.Builder().url(LOGIN+"devicecode").post(new FormBody.Builder()
                    .add("client_id",id).add("scope","https://graph.microsoft.com/Files.Read").build()).build());
                String code=device.getString("user_code"),url=device.getString("verification_uri");
                ui(seq,()->status.setText("Trên điện thoại, mở "+url+"  •  Nhập mã "+code+"  •  Kiểm tra tên ứng dụng trước khi đồng ý."));
                int wait=Math.max(5,device.optInt("interval",5));
                long end=SystemClock.elapsedRealtime()+device.getLong("expires_in")*1000;
                while(seq==generation && SystemClock.elapsedRealtime()<end){
                    Thread.sleep(wait*1000L);
                    if(seq!=generation)return;
                    JSONObject result=request(new Request.Builder().url(LOGIN+"token").post(new FormBody.Builder()
                        .add("client_id",id).add("grant_type","urn:ietf:params:oauth:grant-type:device_code")
                        .add("device_code",device.getString("device_code")).build()).build());
                    if(result.has("access_token")){
                        String t=result.getString("access_token");ui(seq,()->{token=t;signedIn();});return;
                    }
                    String err=result.optString("error");
                    if(err.equals("slow_down"))wait+=5;
                    else if(!err.equals("authorization_pending"))break;
                }
                ui(seq,()->status.setText("Mã đã hết hạn hoặc yêu cầu bị từ chối. Chọn OneDrive để thử lại."));
            }catch(Exception e){ui(seq,()->status.setText("Không thể kết nối OneDrive. Kiểm tra Client ID, mạng và public client."));}
        });
    }
    private void home(){trail.clear();enter(new Place(google?"Google Drive":"OneDrive","",null));}
    private void find(){
        String q=query.getText().toString().trim();
        if(token==null){status.setText("Hãy kết nối Google Drive hoặc OneDrive trước");return;}
        if(q.isEmpty())home();else enter(new Place("Tìm \""+q+"\"","",q));
    }
    private void enter(Place p){trail.push(p);open(p);}
    private boolean up(){
        if(trail.size()<2)return false;
        trail.pop();open(trail.peek());return true;
    }
    @Override public void onBackPressed(){if(!up())super.onBackPressed();}
    private static boolean film(String mime,String name){
        return mime.startsWith("video/")||name.toLowerCase(Locale.ROOT).matches(".*[.](mkv|avi|mp4|webm|mov|m4v|ts|m2ts|mts|mpg|mpeg|flv|wmv|vob|3gp|rmvb)$");
    }
    /** Address of the first result page, null for the fixed Google start screen. */
    private static String address(boolean g,Place p){
        if(!g){
            String part=p.find!=null?"/root/search(q='"+Uri.encode(p.find.replace("'","''"))+"')":p.id.isEmpty()?"/root/children":"/items/"+Uri.encode(p.id)+"/children";
            return M+part+"?$top=200&$select=id,name,size,file,folder";
        }
        if(p.id.equals("drives"))return "https://www.googleapis.com/drive/v3/drives?pageSize=100&fields=nextPageToken,drives(id,name)";
        String where;
        if(p.find!=null)where="name contains '"+p.find.replace("\\","\\\\").replace("'","\\'")+"'";
        else if(p.id.isEmpty())return null;
        else if(p.id.equals("shared"))where="sharedWithMe = true";
        else where="'"+p.id.replace("'","")+"' in parents";
        // Name filters cannot match extensions in the middle of a token, so types are filtered here instead.
        return G+"?pageSize=1000&supportsAllDrives=true&includeItemsFromAllDrives=true&orderBy="+Uri.encode("folder,name_natural")
            +(p.find!=null?"&corpora=allDrives":"")
            +"&fields="+Uri.encode("nextPageToken,files(id,name,size,mimeType,shortcutDetails(targetId,targetMimeType))")
            +"&q="+Uri.encode("trashed = false and "+where);
    }
    private void open(Place p){
        if(token==null){status.setText("Hãy kết nối Google Drive hoặc OneDrive trước");return;}
        boolean g=google;String first=address(g,p),access=token;
        int seq=++generation;if(job!=null)job.cancel(true);
        movies.clear();results.setAdapter(null);
        if(first==null){
            movies.add(new Item("Drive của tôi","root",0,true,"root"));
            movies.add(new Item("Được chia sẻ với tôi","shared",0,true,"shared"));
            movies.add(new Item("Bộ nhớ dùng chung","drives",0,true,"drives"));
            show(p,"Chọn nơi cần mở");return;
        }
        status.setText("Đang đọc "+p.title+"…");
        job=worker.submit(()->{
            ArrayList<Item> found=new ArrayList<>();
            try{
                String page=first;
                // Follow every result page so that no child is missing.
                while(page!=null&&found.size()<CAP){
                    HttpUrl target=HttpUrl.get(page);
                    if(!target.isHttps() || !target.host().equals(g?"www.googleapis.com":"graph.microsoft.com") || target.port()!=443)throw new IOException();
                    JSONObject data=request(new Request.Builder().url(target).header("Authorization","Bearer "+access).build());
                    JSONArray list=data.optJSONArray(!g?"value":p.id.equals("drives")?"drives":"files");
                    if(list==null)throw new IOException("Bad reply");
                    for(int i=0;i<list.length();i++){
                        JSONObject f=list.getJSONObject(i);String name=f.getString("name"),id=f.getString("id"),mime;boolean dir;
                        if(g){
                            mime=f.optString("mimeType");dir=p.id.equals("drives")||mime.equals(DIR);
                            JSONObject link=f.optJSONObject("shortcutDetails");
                            if(link!=null){id=link.optString("targetId");mime=link.optString("targetMimeType");dir=mime.equals(DIR);}
                        }else{
                            dir=f.has("folder");JSONObject file=f.optJSONObject("file");mime=file==null?"":file.optString("mimeType");
                        }
                        if(id.isEmpty())continue;
                        if(dir)found.add(new Item(name,id,0,true,id));
                        else if(film(mime,name))found.add(new Item(name,media(g,id),f.optLong("size",0),false,id));
                    }
                    String more=data.optString(g?"nextPageToken":"@odata.nextLink","");
                    page=more.isEmpty()?null:g?first+"&pageToken="+Uri.encode(more):more;
                    int n=found.size();if(page!=null)ui(seq,()->status.setText(p.title+"  •  Đã đọc "+n+" mục…"));
                }
                ui(seq,()->{
                    movies.addAll(found);
                    show(p,found.isEmpty()?"Không có thư mục hoặc video":found.size()+" mục");
                });
            }catch(Exception e){ui(seq,()->{
                boolean expired=("HTTP 401").equals(e.getMessage());
                if(expired&&g&&!retried){retried=true;status.setText("Đang nối lại phiên Google…");authorizeGoogle(seq);return;}
                ErrorLog.add(this,"Tài khoản","Chưa đọc được danh sách  "+e.getClass().getSimpleName()+"  "+e.getMessage());
                status.setText(expired?"Phiên đã hết hạn. Chọn lại dịch vụ để kết nối.":"Chưa đọc được danh sách. Kiểm tra quyền, mạng hoặc thử lại.");
            });}
        });
    }
    private boolean retried;
    private void show(Place p,String note){
        retried=false;
        results.setAdapter(new ArrayAdapter<Item>(this,android.R.layout.simple_list_item_1,movies));
        StringBuilder path=new StringBuilder();
        for(Iterator<Place> i=trail.descendingIterator();i.hasNext();){if(path.length()>0)path.append("  ›  ");path.append(i.next().title);}
        status.setText(path+"  •  "+note);
        if(!movies.isEmpty()){results.requestFocus();results.setSelection(Math.min(p.row,movies.size()-1));}
    }
    @Override protected void onDestroy(){generation++;active=null;worker.shutdownNow();super.onDestroy();}
}
