package vn.vela.tv;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;

/** One palette and one focus behaviour for every screen. */
final class Ui {
    static final int INK=0xff0b0d12,PANEL=0xff161a22,RAISED=0xff20262f,LINE=0xff2b313d,TEXT=0xfff5f3ee,MUTED=0xff98a0ae,GOLD=0xffe9c583;
    static final Typeface MEDIUM=Typeface.create("sans-serif-medium",Typeface.NORMAL),LIGHT=Typeface.create("sans-serif-light",Typeface.NORMAL);
    private static final int[] FOCUSED={android.R.attr.state_focused},PRESSED={android.R.attr.state_pressed},SELECTED={android.R.attr.state_selected},NONE={};
    static int dp(Context c,float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    static GradientDrawable box(Context c,int fill,int stroke,float radius){
        GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(c,radius));
        if(stroke!=0)g.setStroke(Math.max(1,dp(c,1)),stroke);return g;
    }
    /** Quiet at rest, solid light when focused, gold while pressed. */
    static StateListDrawable states(Context c,int fill,float radius){
        StateListDrawable s=new StateListDrawable();
        s.addState(PRESSED,box(c,GOLD,0,radius));s.addState(FOCUSED,box(c,TEXT,0,radius));
        s.addState(SELECTED,box(c,TEXT,0,radius));s.addState(NONE,box(c,fill,0,radius));return s;
    }
    static ColorStateList ink(int normal){
        return new ColorStateList(new int[][]{PRESSED,FOCUSED,SELECTED,NONE},new int[]{INK,INK,INK,normal});
    }
    static void lift(View v){
        v.setOnFocusChangeListener((x,on)->x.animate().scaleX(on?1.05f:1).scaleY(on?1.05f:1).setDuration(130).start());
    }
    static void card(Button b,int fill,int color){
        Context c=b.getContext();b.setAllCaps(false);b.setSingleLine();b.setEllipsize(TextUtils.TruncateAt.END);
        b.setStateListAnimator(null);b.setBackground(states(c,fill,12));b.setTextColor(ink(color));b.setTypeface(MEDIUM);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(c,14),0,dp(c,14),0);lift(b);
    }
    static void primary(Button b){card(b,GOLD,INK);}
    static TextView text(Context c,String s,float size,int color,Typeface face){
        TextView t=new TextView(c);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setTypeface(face);
        t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);t.setGravity(Gravity.CENTER_VERTICAL);return t;
    }
    /** Let focused cards grow over their neighbours. */
    static void open(ViewGroup... groups){for(ViewGroup g:groups){g.setClipChildren(false);g.setClipToPadding(false);}}
}
