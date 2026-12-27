package vn.vela.tv;

import java.io.IOException;
import okhttp3.*;

/** Per-player only. Reuse the media response and the confirmed URL for later seeks. */
final class DriveMedia implements Interceptor {
    private final PublicDrive file;
    private volatile String confirmed;
    DriveMedia(PublicDrive f){ file=f; }
    String url(String original){String u=confirmed;return u==null?original:u;}
    @Override public Response intercept(Chain chain)throws IOException{
        Request in=chain.request();
        if(file==null||file.folder||!in.url().toString().equals(file.download()))return chain.proceed(in);
        Request request=in.newBuilder().url(url(file.download())).build();
        Response response=chain.proceed(request);
        if(!response.isSuccessful()||!response.header("Content-Type","").regionMatches(true,0,"text/html",0,9))
            return response;
        HttpUrl finalUrl=response.request().url();
        if(!finalUrl.isHttps()||finalUrl.port()!=443||!finalUrl.host().equals("drive.usercontent.google.com")||
           !finalUrl.encodedPath().equals("/download"))return response;
        String next;
        try{next=file.confirmation(response.peekBody(262144).string());}
        catch(IOException e){response.close();throw e;}
        if(next==null||next.equals(request.url().toString()))return response;
        response.close();
        Response media=chain.proceed(in.newBuilder().url(next).build());
        if(media.isSuccessful()&&!media.header("Content-Type","").regionMatches(true,0,"text/html",0,9))
            confirmed=next;
        return media;
    }
}
