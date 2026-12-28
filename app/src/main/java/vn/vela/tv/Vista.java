package vn.vela.tv;
import android.app.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.text.TextUtils;

final class Vista extends LinearLayout {
    final TextView kicker,title,desc;
    final Button recent;
    float progress;Bitmap image;
    final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path=new Path();
    final Browser owner;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    Vista(Browser b){
        super(b);owner=b;setWillNotDraw(false);setGravity(Gravity.CENTER_VERTICAL);
        setOrientation(VERTICAL);setPadding(dp(28),dp(6),dp(28),dp(8));
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xff1b1f29,0xff221f22,0xff3b2f22});
        bg.setCornerRadius(dp(20));setBackground(bg);setClipToOutline(true);
        kicker=line("",12,Ui.GOLD);kicker.setLetterSpacing(.14f);kicker.setTypeface(Ui.MEDIUM);
        title=line("",26,Ui.TEXT);title.setTypeface(Ui.MEDIUM);title.setPadding(0,dp(2),0,dp(2));
        desc=line("",14,Ui.MUTED);
        recent=new Button(b);recent.setTextSize(14);
        LinearLayout actions=new LinearLayout(b);
        Ui.open(actions);
        LayoutParams p=new LayoutParams(-1,dp(40));p.topMargin=dp(10);addView(actions,p);
        accent(recent);actions.addView(recent,new LayoutParams(-2,-1));
        Button dubbed=new Button(b);dubbed.setText("Phim Thuyết Minh");dubbed.setTextSize(14);
        Ui.card(dubbed,Ui.RAISED,Ui.GOLD);
        dubbed.setOnClickListener(v->b.hay().menu());
        LayoutParams film=new LayoutParams(-2,-1);film.leftMargin=dp(12);
        actions.addView(dubbed,film);
        Button drive=new Button(b);drive.setText("Drive gốc");drive.setTextSize(14);
        Ui.card(drive,Ui.RAISED,Ui.GOLD);drive.setOnClickListener(v->b.driveOriginal());
        LayoutParams file=new LayoutParams(-2,-1);file.leftMargin=dp(12);actions.addView(drive,file);
    }
    TextView line(String text,int size,int color){
        TextView t=new TextView(owner);t.setText(text);t.setTextSize(size);t.setTextColor(color);
        t.setSingleLine(true);t.setEllipsize(TextUtils.TruncateAt.END);addView(t);return t;
    }
    static void accent(Button b){Ui.primary(b);}
    void refresh(){
        History.Entry e=null;
        if(Quick.settings(owner).getBoolean("remember",true))
            for(History.Entry item:History.read(owner))if(item.pos>0){e=item;break;}
        final History.Entry last=e;image=e!=null&&e.link.equals(Lounge.stillLink)?Lounge.still:null;
        progress=e==null||e.duration<=0?0:Math.min(1f,(float)e.pos/e.duration);invalidate();
        kicker.setText(e==null?"XIN CHÀO":"XEM TIẾP");
        title.setText(e==null?"Tối nay xem gì?":e.title);
        desc.setText(e==null?"Mở truyền hình, kho phim hoặc dán liên kết video.":"Đã xem "+Quick.clock(e.pos)+(e.duration>e.pos?"   ·   còn "+Quick.clock(e.duration-e.pos):""));
        recent.setText(e==null?"＋  Dán liên kết":"▶   Phát");
        recent.setOnClickListener(v->{if(last==null)owner.pasteLink();else History.ask(owner,last,pos->owner.replay(last,pos));});
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float w=getWidth(),h=getHeight();
        ink.setShader(new RadialGradient(w*.86f,h*.1f,h*2.6f,0x40e9c583,0x00e9c583,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,ink);ink.setShader(null);
        if(image!=null&&w>dp(460)&&h>dp(124)){
            float ww=Math.min(w*.25f,h*1.4f),hh=ww*9/16;
            RectF box=new RectF(w-ww-dp(22),(h-hh)/2,w-dp(22),(h+hh)/2);
            path.reset();path.addRoundRect(box,dp(12),dp(12),Path.Direction.CW);
            c.save();c.clipPath(path);c.drawBitmap(image,null,box,null);c.restore();
        }
        if(progress>0){
            float left=dp(26),right=w-dp(26),bottom=h-dp(8);
            ink.setColor(0x33ffffff);c.drawRoundRect(left,bottom-dp(3),right,bottom,dp(2),dp(2),ink);
            ink.setColor(Ui.GOLD);c.drawRoundRect(left,bottom-dp(3),left+(right-left)*progress,bottom,dp(2),dp(2),ink);
        }
    }
}
