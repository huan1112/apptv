package vn.vela.tv;
import android.app.Activity;
import android.content.*;
import android.speech.RecognizerIntent;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import java.util.List;

final class Voice {
    static final int REQUEST=416;
    interface Done {void input(String text);}
    private Done receiver;
    void start(Activity a,EditText box,Done done){
        if(receiver!=null)return;
        receiver=done;
        Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"vi-VN")
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,3)
            .putExtra(RecognizerIntent.EXTRA_PROMPT,"Nói tên phim hoặc từ khóa");
        try{a.startActivityForResult(i,REQUEST);}
        catch(ActivityNotFoundException|SecurityException ex){
            receiver=null;box.requestFocus();
            box.post(()->a.getSystemService(InputMethodManager.class).showSoftInput(box,InputMethodManager.SHOW_IMPLICIT));
            Quick.say(a,"Thiết bị chưa có nhận giọng nói. Hãy dùng bàn phím.");
        }
    }
    void result(Activity a,int code,Intent data){
        Done done=receiver;receiver=null;
        if(done==null||code!=Activity.RESULT_OK)return;
        List<String> matches=data==null?null:data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if(matches!=null)for(String s:matches)if(s!=null&&!s.trim().isEmpty()){
            done.input(s.trim());return;
        }
        Quick.say(a,"Chưa nghe rõ. Hãy chọn Mic để thử lại.");
    }
}
