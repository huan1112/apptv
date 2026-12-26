package vn.vela.tv;

import android.os.ProxyFileDescriptorCallback;
import android.system.*;
import okhttp3.*;
import java.io.*;

// File descriptor for authenticated VLC playback. Keep one streaming response
// across adjacent reads and start a new byte range only on a real seek.
final class RemoteFile extends ProxyFileDescriptorCallback {
    private final long length;
    private final String url;
    private volatile Call call;
    private volatile boolean closed;
    private Response response;
    private InputStream stream;
    private long cursor=-1;
    RemoteFile(String url,long length){this.url=url;this.length=length;}
    @Override public long onGetSize(){return length;}
    @Override public int onRead(long offset,int size,byte[] out)throws ErrnoException{
        if(offset>=length)return 0;
        try{
            if(closed || offset<0)throw new IOException();
            if(stream==null || offset!=cursor){
                end();
                Request req=new Request.Builder().url(url).header("Range","bytes="+offset+"-").header("Accept-Encoding","identity").build();
                call=Cloud.STREAM.newCall(req);
                if(closed)throw new IOException();
                response=call.execute();
                boolean ranged=response.code()==206 && response.header("Content-Range","").startsWith("bytes "+offset+"-");
                if(!ranged && !(offset==0 && response.code()==200))throw new IOException();
                stream=new BufferedInputStream(response.body().byteStream(),256*1024);cursor=offset;
            }
            int total=0,max=(int)Math.min(length-offset,size);
            while(total<max){
                int n=stream.read(out,total,max-total);
                if(n<0)throw new EOFException();
                total+=n;cursor+=n;
            }
            return total;
        }catch(IOException|RuntimeException e){end();throw new ErrnoException("read",OsConstants.EIO);}
    }
    private void end(){if(response!=null)response.close();response=null;stream=null;cursor=-1;}
    void cancel(){closed=true;Call c=call;if(c!=null)c.cancel();}
    @Override public void onRelease(){cancel();end();}
}
