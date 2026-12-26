package vn.vela.tv;

import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;
import okhttp3.*;

/** Fetches a public folder. Rust reads the bytes, see native/src/drive.rs. */
final class DriveList {
    /** Message is safe to show to the viewer. */
    static final class Reason extends IOException {
        Reason(String text){super(text);}
    }
    static String embed(PublicDrive d){
        return "https://drive.google.com/embeddedfolderview?id="+d.id+(d.key.isEmpty()?"":"&resourcekey="+d.key);
    }
    private static byte[] get(OkHttpClient client,String url,Consumer<Call> track)throws IOException{
        Call call=client.newCall(new Request.Builder().url(url).build());
        track.accept(call);
        try(Response r=call.execute()){
            String host=r.request().url().host();
            if(host.equals("accounts.google.com")||r.code()==401||r.code()==403)
                throw new Reason("Thư mục chưa được chia sẻ công khai. Chủ thư mục cần bật \"Bất kỳ ai có đường liên kết\", hoặc mở bằng mục Tài khoản.");
            if(r.code()==404)throw new Reason("Thư mục đã bị xóa hoặc sai liên kết.");
            if(r.code()==429)throw new Reason("Google đang giới hạn lượt truy cập. Hãy thử lại sau ít phút.");
            if(!r.isSuccessful())throw new Reason("Drive trả về HTTP "+r.code());
            if(!host.equals("drive.google.com"))throw new IOException("Unexpected host");
            return Guest.data(r,12*1024*1024);
        }
    }
    /** Listing plus a note when Drive kept some rows back. */
    static final class Rows extends ArrayList<PublicDrive> {boolean partial;}
    private static Rows rows(String text){
        Rows list=new Rows();list.partial=text.startsWith("PART");
        for(String line:text.split("\n")){
            String[] f=line.split("\t",4);
            if(f.length==4)list.add(new PublicDrive(f[1],f[2],f[3],f[0].equals("D")));
        }
        return list;
    }
    /** Small folders cost one request. Larger ones load only what Rust still needs. */
    static Rows fetch(OkHttpClient client,PublicDrive dir,Consumer<Call> track)throws IOException{
        byte[] page=null,embed=null;IOException fail=null;
        try{page=get(client,dir.page(),track);}catch(IOException e){fail=e;}
        String result=page==null?"":Core.folder(page,null,null);
        if(result.isEmpty()||result.startsWith("MORE")){
            try{embed=get(client,embed(dir),track);}catch(IOException e){if(fail==null)fail=e;}
            String more=Core.folder(page,embed,null);if(!more.isEmpty())result=more;
        }
        if(result.startsWith("SORT")||result.startsWith("MORE")){
            try{result=Core.folder(page,embed,get(client,dir.page()+"&sort=14&direction=d",track));}catch(IOException ignored){}
        }
        if(result.isEmpty())throw fail==null?new IOException("Unreadable folder"):fail;
        Rows list=rows(result);if(!result.startsWith("OK"))list.partial=true;
        return list;
    }
}
