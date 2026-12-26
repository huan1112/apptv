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
    private float progress;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    Poster(Context c,float height){
        super(c);setOrientation(VERTICAL);setBackground(Ui.states(c,Ui.PANEL,14));int p=Ui.dp(c,5);setPadding(p,p,p,p);
        FrameLayout frame=new FrameLayout(c);frame.setBackground(Ui.box(c,Ui.RAISED,0,10));frame.setClipToOutline(true);
        kind=Ui.text(c,"",26,0x66e9c583,Ui.LIGHT);kind.setGravity(Gravity.CENTER);frame.addView(kind,-1,-1);
        picture=new ImageView(c);picture.setScaleType(ImageView.ScaleType.CENTER_CROP);frame.addView(picture,-1,-1);
        addView(frame,new LayoutParams(-1,Ui.dp(c,height)));
        title=Ui.text(c,"",13,Ui.TEXT,Ui.MEDIUM);title.setSingleLine(false);title.setLines(2);title.setTextColor(Ui.ink(Ui.TEXT));
        title.setPadding(Ui.dp(c,6),Ui.dp(c,4),Ui.dp(c,6),Ui.dp(c,2));addView(title,new LayoutParams(-1,-2));
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
    }
    /** For rails, where each card takes the focus itself. */
    Poster alone(){setFocusable(true);setClickable(true);Ui.lift(this);return this;}
    void show(String name,String mark,float part){
        title.setText(name);kind.setText(mark);progress=part;setContentDescription(name);invalidate();
    }
    @Override protected void dispatchDraw(Canvas c){
        super.dispatchDraw(c);if(progress<=0)return;
        float h=Ui.dp(getContext(),3),l=getPaddingLeft(),r=getWidth()-getPaddingRight(),y=getPaddingTop()+getChildAt(0).getHeight()-h;
        paint.setColor(0x99000000);c.drawRect(l,y,r,y+h,paint);
        paint.setColor(Ui.GOLD);c.drawRect(l,y,l+(r-l)*Math.min(1,progress),y+h,paint);
    }
}
