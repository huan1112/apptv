package vn.vela.tv;
import android.app.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import android.graphics.Bitmap;
import java.util.*;
final class Lounge extends HorizontalScrollView {
 static Bitmap still; static String stillLink;
 static void cover(Cinema a){
 String link=a.getIntent().getStringExtra("historyLink"); if(link==null||!Quick.settings(a).getBoolean("remember",true)||a.screen==null||a.player==null||!a.player.isPlaying())return;
 View v=a.screen.getVideoSurfaceView(); if(!(v instanceof SurfaceView)||!v.isAttachedToWindow()||v.getWidth()==0)return;
 try{Bitmap b=Bitmap.createBitmap(224,126,Bitmap.Config.RGB_565); PixelCopy.request((SurfaceView)v,b,code->{if(code==PixelCopy.SUCCESS&&Quick.settings(a).getBoolean("remember",true)){still=b;stillLink=link;}},new android.os.Handler(android.os.Looper.getMainLooper()));}catch(RuntimeException ignored){}
 }
 static List<History.Entry> films(Context c){return History.decode(Quick.settings(c).getString("films","[]"));}
 static boolean has(Context c,String url){for(History.Entry e:films(c))if(e.link.equals(url))return true;return false;}
 static void favorite(Activity a,String link,String title){
 if(link==null||!link.equals(History.safe(link))){Quick.say(a,"Chỉ lưu được liên kết phim ổn định");return;}
 List<History.Entry> all=films(a);boolean removed=all.removeIf(e->e.link.equals(link));if(!removed)History.update(all,new History.Entry(link,History.name(link,title),0,0));Quick.settings(a).edit().putString("films",History.encode(all)).apply();Quick.say(a,removed?"Đã bỏ yêu thích":"Đã thêm phim vào yêu thích");
 }
 final Browser owner; final LinearLayout row;
 Lounge(Browser b){super(b);owner=b;setHorizontalScrollBarEnabled(false);row=new LinearLayout(b);addView(row);setPadding(dp(18),dp(6),dp(18),dp(6));Ui.open(this,row);}
 TextView label;
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 Button item(String label,Runnable action){Button b=new Button(owner);Ui.card(b,Ui.PANEL,Ui.TEXT);b.setTextSize(15);b.setText(label);b.setMaxWidth(dp(240));b.setOnClickListener(v->action.run());LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(54));p.rightMargin=dp(10);row.addView(b,p);return b;}
 void refresh(){
 row.removeAllViews();SharedPreferences tv=owner.getSharedPreferences("lineup",0);int last=tv.getInt("recent",-1);
 for(int i=-1;i<Channels.names.length;i++){int n=i<0?last:i;if(n<0||n>=Channels.names.length||i>=0&&(n==last||!tv.getBoolean("star."+Channels.slugs[n],false)))continue;item((i<0?"▶   ":"★   ")+Channels.names[n],()->owner.startActivity(new Intent(owner,LiveTV.class).putExtra("channel",n)));}
 Map<String,History.Entry> byLink=new HashMap<>();if(Quick.settings(owner).getBoolean("remember",true))for(History.Entry e:History.read(owner))byLink.put(e.link,e);
 for(History.Entry movie:films(owner)){History.Entry e=byLink.getOrDefault(movie.link,movie);Button b=item("★  "+movie.title,()->History.ask(owner,e,pos->owner.replay(e,pos)));b.setOnLongClickListener(v->{favorite(owner,e.link,e.title);refresh();return true;});}
 boolean none=row.getChildCount()==0;
 if(none)for(int n:new int[]{0,2,10,11,12,17})item(Channels.names[n],()->owner.startActivity(new Intent(owner,LiveTV.class).putExtra("channel",n)));
 if(label!=null)label.setText(none?"Kênh gợi ý":"Kênh và phim của bạn");
 }}
