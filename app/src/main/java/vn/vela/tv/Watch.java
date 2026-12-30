package vn.vela.tv;
import android.widget.*;
import java.util.List;

/** Home rail of films that were started. */
final class Watch extends HorizontalScrollView {
    private final Browser owner;private final LinearLayout row;
    TextView label;
    Watch(Browser b){
        super(b);owner=b;row=new LinearLayout(b);addView(row);setHorizontalScrollBarEnabled(false);
        int x=Ui.dp(b,18),y=Ui.dp(b,6);setPadding(x,y,x,y);Ui.open(this,row);
    }
    void refresh(){
        row.removeAllViews();int n=0;
        if(Quick.settings(owner).getBoolean("remember",true))for(History.Entry e:History.read(owner)){
            if(n++==12)break;
            Poster p=new Poster(owner,76).alone();PublicDrive f=PublicDrive.parse(e.link);
            p.show(e.title,"▶",e.pos==0?1:e.duration>0?(float)e.pos/e.duration:0);
            if(f!=null)Art.cover(p.picture,f,owner.index);
            else{
                HayFeed.Episode ep=HayFeed.saved(e.link);
                if(ep!=null)Art.film(p.picture,new HayFeed.Film(ep.id,e.title,null,0,0),300,null);
            }
            p.setOnClickListener(v->History.ask(owner,e,pos->owner.replay(e,pos)));
            p.setOnLongClickListener(v->{Lounge.favorite(owner,e.link,e.title);owner.updateHome();return true;});
            LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(Ui.dp(owner,146),-2);q.rightMargin=Ui.dp(owner,10);row.addView(p,q);
        }
        setVisibility(n==0?GONE:VISIBLE);if(label!=null)label.setVisibility(getVisibility());
    }
}
