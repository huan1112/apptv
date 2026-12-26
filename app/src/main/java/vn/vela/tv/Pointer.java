package vn.vela.tv;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;

/** A cursor driven by the remote, for web pages that expect a mouse or a finger. */
final class Pointer extends View {
    private final Steer steer=new Steer();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow=new Path();
    private final ViewTreeObserver.OnGlobalFocusChangeListener focus=(a,b)->invalidate();
    private View web;
    private boolean pressed;
    private long downAt;
    Pointer(Context c){super(c);setFocusable(false);setClickable(false);}
    static boolean wanted(Context c){return Quick.settings(c).getBoolean("pointer",true);}
    /** Null takes the cursor away. */
    void attach(View page){web=page;pressed=false;invalidate();}
    private float dp(float n){return n*getResources().getDisplayMetrics().density;}
    /** True when the key was used by the cursor. `above` runs when the cursor is pushed past the top of the page. */
    boolean key(KeyEvent e,Runnable above){
        if(web==null||!web.hasFocus())return false;
        int k=e.getKeyCode();boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        if(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER||k==KeyEvent.KEYCODE_NUMPAD_ENTER){
            if(down&&e.getRepeatCount()==0){steer.place(web.getWidth(),web.getHeight());downAt=SystemClock.uptimeMillis();pressed=true;touch(MotionEvent.ACTION_DOWN);}
            else if(!down&&pressed){pressed=false;touch(MotionEvent.ACTION_UP);}
            return true;
        }
        int dx=k==KeyEvent.KEYCODE_DPAD_LEFT?-1:k==KeyEvent.KEYCODE_DPAD_RIGHT?1:0;
        int dy=k==KeyEvent.KEYCODE_DPAD_UP?-1:k==KeyEvent.KEYCODE_DPAD_DOWN?1:0;
        if(dx==0&&dy==0)return false;
        if(!down)return true;
        float unit=Steer.step(e.getRepeatCount(),dp(16));
        float[] past=steer.move(dx*unit,dy*unit,web.getWidth(),web.getHeight());
        if(past[1]<0&&!web.canScrollVertically(-1)){above.run();}
        else{
            int across=past[0]!=0&&web.canScrollHorizontally(past[0]<0?-1:1)?Math.round(past[0]*2):0;
            int along=past[1]!=0&&web.canScrollVertically(past[1]<0?-1:1)?Math.round(past[1]*2):0;
            if(across!=0||along!=0)web.scrollBy(across,along);
        }
        invalidate();return true;
    }
    private void touch(int action){
        MotionEvent m=MotionEvent.obtain(downAt,SystemClock.uptimeMillis(),action,steer.x,steer.y,0);
        m.setSource(InputDevice.SOURCE_TOUCHSCREEN);web.dispatchTouchEvent(m);m.recycle();invalidate();
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();getViewTreeObserver().addOnGlobalFocusChangeListener(focus);}
    @Override protected void onDetachedFromWindow(){getViewTreeObserver().removeOnGlobalFocusChangeListener(focus);super.onDetachedFromWindow();}
    @Override protected void onDraw(Canvas c){
        if(web==null||!web.hasFocus()||!web.isShown()||web.getWidth()==0)return;
        int[] page=new int[2],own=new int[2];web.getLocationInWindow(page);getLocationInWindow(own);
        steer.place(web.getWidth(),web.getHeight());
        float x=page[0]-own[0]+steer.x,y=page[1]-own[1]+steer.y,u=dp(1);
        arrow.reset();arrow.moveTo(x,y);arrow.lineTo(x,y+22*u);arrow.lineTo(x+5*u,y+17*u);arrow.lineTo(x+9*u,y+25*u);
        arrow.lineTo(x+13*u,y+23*u);arrow.lineTo(x+9*u,y+15*u);arrow.lineTo(x+16*u,y+15*u);arrow.close();
        paint.setStyle(Paint.Style.FILL);paint.setColor(pressed?Ui.GOLD:0xffffffff);c.drawPath(arrow,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2*u);paint.setColor(Ui.INK);c.drawPath(arrow,paint);
    }
}
