package vn.vela.tv;
import android.app.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

final class Sheet {
    static Dialog show(Activity a,String heading,String body,String[] labels,Runnable... actions){
        float d=a.getResources().getDisplayMetrics().density;
        int pad=(int)(20*d);
        Dialog dlg=new Dialog(a);dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll=new ScrollView(a);
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad,pad,pad,pad);scroll.addView(box);
        TextView tag=new TextView(a);tag.setText("VELA");tag.setTextSize(12);tag.setTextColor(Ui.GOLD);box.addView(tag);
        TextView title=new TextView(a);title.setText(heading);title.setTextSize(22);title.setMaxLines(2);
        title.setTextColor(0xffffffff);title.setPadding(0,pad/3,0,pad/3);box.addView(title);
        TextView info=new TextView(a);info.setId(android.R.id.message);info.setText(body);info.setTextSize(15);info.setTextColor(Ui.MUTED);
        info.setPadding(0,0,0,pad/2);box.addView(info);
        LinearLayout row=new LinearLayout(a);box.addView(row,new LinearLayout.LayoutParams(-1,-2));
        for(int i=0;i<labels.length;i++){
            final int index=i;
            Button b=new Button(a);b.setText(labels[i]);b.setAllCaps(false);
            b.setAutoSizeTextTypeUniformWithConfiguration(11,16,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            if(i==0)Vista.accent(b);
            else{Ui.card(b,Ui.RAISED,Ui.TEXT);b.setPadding(0,0,0,0);}
            b.setOnClickListener(v->{dlg.dismiss();actions[index].run();});
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,(int)(48*d),i==0?1.45f:1f);
            if(i>0)p.leftMargin=(int)(8*d);row.addView(b,p);
        }
        dlg.setContentView(scroll);
        GradientDrawable bg=new GradientDrawable();bg.setColor(Ui.PANEL);bg.setCornerRadius(22*d);
        bg.setStroke((int)d,Ui.LINE);dlg.getWindow().setBackgroundDrawable(bg);
        dlg.show();dlg.getWindow().setLayout(Math.min((int)(540*d),(int)(a.getResources().getDisplayMetrics().widthPixels*.9f)),-2);
        row.getChildAt(0).requestFocus();return dlg;
    }
}
