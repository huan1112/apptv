package vn.vela.tv;
import android.content.Intent;
import android.net.Uri;
import android.widget.*;

/** Channels run by the studios themselves that keep publishing films dubbed in Vietnamese. */
final class Dubbed extends HorizontalScrollView {
    /** name, YouTube channel id */
    static final String[][] CHANNELS={{"iQIYI Phim Thuyết Minh","UC_mLtI_EeKBXkNew8QsFkYg"},{"YOUKU Phim Thuyết Minh","UCS8ZiSe7Mc7yQ0eltBs8cbg"}};
    static String url(String id){return "https://www.youtube.com/channel/"+id+"/videos";}
    Dubbed(Browser b){
        super(b);setHorizontalScrollBarEnabled(false);
        LinearLayout row=new LinearLayout(b);addView(row);
        int x=Ui.dp(b,18),y=Ui.dp(b,6);setPadding(x,y,x,y);Ui.open(this,row);
        Poster tv=new Poster(b,76).alone();tv.channel("Kho phim thuyết minh","VELA",0xff64462d);
        tv.setOnClickListener(v->b.hay().menu());
        LinearLayout.LayoutParams gap=new LinearLayout.LayoutParams(Ui.dp(b,190),-2);gap.rightMargin=Ui.dp(b,10);row.addView(tv,gap);
        Poster premiere=new Poster(b,76).alone();premiere.channel("Liệt Diễm · Tập 1","Liệt Diễm",0xff663843);
        premiere.setOnClickListener(v->b.browse("https://www.iq.com/play/thuyet-minh-liet-diem-tap-1-ga1cv9dwg8?lang=vi_vn"));
        LinearLayout.LayoutParams card=new LinearLayout.LayoutParams(Ui.dp(b,190),-2);card.rightMargin=Ui.dp(b,10);row.addView(premiere,card);
        for(String[] c:CHANNELS){
            Poster p=new Poster(b,76).alone();
            p.channel(c[0],c[0].split(" ",2)[0],c[0].startsWith("iQIYI")?0xff365932:0xff274b77);
            p.setOnClickListener(v->open(b,url(c[1])));
            LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(Ui.dp(b,190),-2);q.rightMargin=Ui.dp(b,10);row.addView(p,q);
        }
    }
    /** The TV's YouTube app plays best with a remote; without it the channel opens in Vela. */
    private static void open(Browser b,String url){
        try{b.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).setPackage("com.google.android.youtube.tv"));}
        catch(RuntimeException e){b.browse(url);}
    }
}
