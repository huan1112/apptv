package vn.vela.tv;
import android.content.Context;
import android.graphics.*;
import android.view.Gravity;
import android.widget.*;

/** 16:9 picture with a title below. Used on the home rails and in folders. */
final class Poster extends LinearLayout {
    final ImageView picture;
    final TextView title;
    private final TextView kind;
    private final FrameLayout frame;
    /** Quiet colours for cards that have no cover, picked by name so a film keeps its own. */
    private static final int[] TINTS={0xff233047,0xff3a2a3f,0xff1f3b36,0xff45312a,0xff2b3552,0xff3d2530};
    private float progress;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    Poster(Context c,float height){
        super(c);setOrientation(VERTICAL);setBackground(Ui.states(c,Ui.PANEL,14));int p=Ui.dp(c,5);setPadding(p,p,p,p);
        frame=new FrameLayout(c);frame.setBackground(Ui.box(c,Ui.RAISED,0,10));frame.setClipToOutline(true);
        kind=Ui.text(c,"",26,0x66e9c583,Ui.LIGHT);kind.setGravity(Gravity.CENTER);frame.addView(kind,-1,-1);
        picture=new ImageView(c);picture.setScaleType(ImageView.ScaleType.CENTER_CROP);frame.addView(picture,-1,-1);
        addView(frame,new LayoutParams(-1,Ui.dp(c,height)));
        title=Ui.text(c,"",13,Ui.TEXT,Ui.MEDIUM);title.setSingleLine(false);title.setLines(2);title.setTextColor(Ui.ink(Ui.TEXT));
        title.setPadding(Ui.dp(c,6),Ui.dp(c,4),Ui.dp(c,6),Ui.dp(c,2));addView(title,new LayoutParams(-1,-2));
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
    }
    /** For rails, where each card takes the focus itself. */
    Poster alone(){setFocusable(true);setClickable(true);Ui.lift(this);return this;}
    // Offline channel tiles need no network artwork or additional bitmaps.
    void channel(String name,String label,int color){
        show(name,label,0);
        kind.setTextSize(20);kind.setTextColor(0xfff6f8fc);kind.setTypeface(Ui.MEDIUM);
        frame.setBackground(Ui.box(getContext(),color,0,10));
    }
    void show(String name,String mark,float part){
        title.setText(name);progress=part;setContentDescription(name);
        // A film without a cover shows its name where the picture would be; a loaded cover hides it.
        boolean film="▶".equals(mark);int cut=name.indexOf('\n');String head=cut<0?name:name.substring(0,cut);
        int side=film?Ui.dp(getContext(),8):0;kind.setPadding(side,0,side,0);
        kind.setSingleLine(!film);if(film)kind.setMaxLines(3);
        kind.setText(film?head:mark);kind.setTextSize(film?15:26);kind.setTextColor(film?Ui.TEXT:0x66e9c583);kind.setTypeface(film?Ui.MEDIUM:Ui.LIGHT);
        frame.setBackground(Ui.box(getContext(),film?TINTS[(head.hashCode()&0x7fffffff)%TINTS.length]:Ui.RAISED,0,10));
        invalidate();
    }
    @Override protected void dispatchDraw(Canvas c){
        super.dispatchDraw(c);if(progress<=0)return;
        float h=Ui.dp(getContext(),3),l=getPaddingLeft(),r=getWidth()-getPaddingRight(),y=getPaddingTop()+getChildAt(0).getHeight()-h;
        paint.setColor(0x99000000);c.drawRect(l,y,r,y+h,paint);
        paint.setColor(Ui.GOLD);c.drawRect(l,y,l+(r-l)*Math.min(1,progress),y+h,paint);
    }
}
