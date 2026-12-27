package vn.vela.tv;

import android.app.*;
import android.content.Intent;
import android.net.Uri;
import android.widget.*;
import java.util.*;
import okhttp3.*;
import static vn.vela.tv.HayFeed.*;

/** Search local titles first. Only the query is sent to the film catalogue. */
final class Discover {
    final Browser owner;
    Discover(Browser owner){this.owner=owner;}
    void ask(String initial){
        EditText box=new EditText(owner);box.setSingleLine();box.setText(initial);box.setSelectAllOnFocus(true);
        box.setHint("Tên phim, thư mục hoặc kênh TV");
        AlertDialog dialog=new AlertDialog.Builder(owner).setTitle("Tìm phim và TV").setView(box)
            .setMessage("Drive đã ghim  ·  Kênh TV  ·  Tìm trực tuyến trong kho phim")
            .setPositiveButton("Tìm",(d,i)->show(box.getText().toString()))
            .setNeutralButton("Giọng nói",(d,i)->owner.voice.start(owner,box,this::show))
            .setNegativeButton("Đóng",null).create();
        box.setOnEditorActionListener((v,i,e)->{dialog.dismiss();show(box.getText().toString());return true;});
        dialog.show();box.requestFocus();
    }
    void show(String word){
        String q=word.trim(),key=Smart.of(q).query;
        if(key.isEmpty()){ask("");return;}
        ArrayList<String> labels=new ArrayList<>();
        ArrayList<Runnable> actions=new ArrayList<>();
        ArrayAdapter<String> adapter=new ArrayAdapter<>(owner,android.R.layout.simple_list_item_1,labels);
        AlertDialog result=new AlertDialog.Builder(owner).setTitle("Tìm  ·  "+q)
            .setAdapter(adapter,(d,i)->actions.get(i).run())
            .setNeutralButton("Tìm lại",(d,i)->ask(q)).setNegativeButton("Đóng",null).create();
        for(int i=0;i<Channels.names.length;i++){
            if(!Smart.of(Channels.names[i]).matches(key))continue;
            int channel=i;
            labels.add("TV    "+Channels.names[i]);
            actions.add(()->owner.startActivity(new Intent(owner,LiveTV.class).putExtra("channel",channel)));
        }
        labels.add("Kho phim    Xem tất cả kết quả");actions.add(()->owner.hay().find(q));
        result.show();
        owner.index.search(key,rows->{
            if(!result.isShowing())return;
            for(PublicDrive f:rows){
                labels.add("Drive    "+f.title);
                actions.add(()->{if(f.folder)owner.guest().open(f.page());else owner.guest().replay(f,f.title,-1);});
            }
            adapter.notifyDataSetChanged();
        });
        Call call=TvHay.HTTP.newCall(new Request.Builder().url(ROOT+"/?view=tim-kiem&keyword="+Uri.encode(q)).build());
        result.setOnDismissListener(d->call.cancel());
        call.enqueue(new Callback(){
            public void onFailure(Call c,java.io.IOException e){offline();}
            void offline(){owner.runOnUiThread(()->{if(result.isShowing())result.setTitle(q+"  ·  Kho phim chưa kết nối");});}
            public void onResponse(Call c,Response response){
                try(Response r=response){
                    if(!r.isSuccessful()){offline();return;}
                    List<Film> hits=films(Guest.text(r,2000000));
                    owner.runOnUiThread(()->{
                        if(!result.isShowing())return;
                        for(Film f:hits){
                            if(!Smart.of(f.name).matches(key))continue;
                            labels.add(track(f.lang)+"    "+f.name);
                            actions.add(()->owner.hay().episodesFor(f,()->show(q)));
                        }
                        adapter.notifyDataSetChanged();
                    });
                }catch(Exception e){offline();}
            }
        });
    }
}
