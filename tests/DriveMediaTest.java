package vn.vela.tv;
import okhttp3.*;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class DriveMediaTest {
    @Test public void directAndConfirmedReads()throws Exception{
        PublicDrive file=PublicDrive.parse("https://drive.google.com/file/d/1234567890abcdef/view?resourcekey=key-12");
        assertNull(PublicDrive.parse(null));
        for(int mode:new int[]{0,1,2}){
            List<Request> calls=new ArrayList<>();
            OkHttpClient client=new OkHttpClient.Builder().addInterceptor(new DriveMedia(file)).addInterceptor(chain->{
                Request req=chain.request();calls.add(req);
                boolean prompt=mode==1&&req.url().queryParameter("confirm")==null;
                String form="<form id='download-form' method='get' action='https://drive.usercontent.google.com/download'>"+
                    "<input type='hidden' name='id' value='1234567890abcdef'><input type='hidden' name='export' value='download'>"+
                    "<input type='hidden' name='confirm' value='t'></form>";
                return new Response.Builder().request(req).protocol(Protocol.HTTP_1_1)
                    .code(mode==2?403:prompt?200:206).message("fixture")
                    .header("Content-Type",prompt?"text/html":"video/mp4")
                    .body(ResponseBody.create(null,prompt?form:"video")).build();
            }).build();
            for(String range:new String[]{"bytes=0-","bytes=5500000000-"}){
                Request req=new Request.Builder().url(file.download()).header("Range",range).build();
                try(Response r=client.newCall(req).execute()){
                    assertEquals(mode==2?403:206,r.code());
                    assertEquals(range,r.request().header("Range"));
                    assertEquals("key-12",r.request().url().queryParameter("resourcekey"));
                    if(mode==1)assertEquals("t",r.request().url().queryParameter("confirm"));
                }
            }
            assertEquals(mode==1?3:2,calls.size());
        }
    }
}
