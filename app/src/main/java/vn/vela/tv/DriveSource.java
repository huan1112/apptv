package vn.vela.tv;

import android.net.Uri;
import androidx.media3.datasource.*;
import androidx.media3.common.util.UnstableApi;
import java.util.*;
import java.io.*;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Progressive Drive files can place audio and video gigabytes apart. Retain
 * just two forward cursors for one playback. No persistence across sessions.
 */
@UnstableApi
final class DriveSource implements DataSource {
    static final class Pool implements DataSource.Factory {
        private final DataSource.Factory upstream;
        private final Queue<DriveSource> readers=new ConcurrentLinkedQueue<>();
        Pool(DataSource.Factory factory){upstream=factory;}
        public DataSource createDataSource(){
            DriveSource reader=new DriveSource(upstream);
            readers.add(reader);return reader;
        }
        void dispose(){
            // Player.release stops its loader. Avoid blocking the UI on socket closes.
            new Thread(()->{DriveSource s;while((s=readers.poll())!=null)s.shutdown();},"VelaClose").start();
        }
    }
    static final class Cursor {
        final DataSource source;
        long next,end=-1,used;
        DataSpec spec;
        Cursor(DataSource s){source=s;}
        void drop(){
            spec=null;end=-1;
            try{source.close();}catch(IOException ignored){}
        }
        boolean matches(DataSpec s){
            return spec!=null && spec.uri.equals(s.uri) && spec.flags==s.flags &&
                spec.httpRequestHeaders.equals(s.httpRequestHeaders) && spec.uriPositionOffset==s.uriPositionOffset &&
                s.position>=next && s.position-next<=64*1024L && (end<0||s.position<end);
        }
    }
    private final Cursor[] lanes;
    private final byte[] skip=new byte[16384];
    private Cursor active;
    private long tick;
    private boolean disposed;
    DriveSource(DataSource.Factory f){
        lanes=new Cursor[]{new Cursor(f.createDataSource()),new Cursor(f.createDataSource())};
    }
    @Override public void addTransferListener(TransferListener listener){
        for(Cursor c:lanes)c.source.addTransferListener(listener);
    }
    @Override public synchronized long open(DataSpec s)throws IOException{
        if(disposed)throw new IOException("Released");
        if(active!=null)close();
        boolean reusable=s.httpMethod==DataSpec.HTTP_METHOD_GET && s.httpBody==null && s.length==-1;
        Cursor pick=null;
        if(reusable)for(Cursor c:lanes)
            if(c.matches(s)&&(pick==null||c.next>pick.next))pick=c;
        if(pick!=null){
            try{
                while(pick.next<s.position){
                    int n=pick.source.read(skip,0,(int)Math.min(skip.length,s.position-pick.next));
                    if(n<=0)throw new EOFException();
                    pick.next+=n;
                }
                active=pick;pick.used=++tick;
                return pick.end<0?-1:pick.end-pick.next;
            }catch(IOException stale){pick.drop();}
        }
        pick=lanes[0].spec==null?lanes[0]:lanes[1].spec==null?lanes[1]:
            lanes[0].used<=lanes[1].used?lanes[0]:lanes[1];
        if(pick.spec!=null)pick.drop();
        try{
            long size=pick.source.open(s);
            pick.spec=reusable?s:null;pick.next=s.position;pick.end=size<0?-1:size+s.position;
            active=pick;pick.used=++tick;return size;
        }catch(IOException|RuntimeException e){pick.drop();throw e;}
    }
    @Override public synchronized int read(byte[] b,int off,int len)throws IOException{
        if(active==null)throw new IOException("Closed");
        try{
            int n=active.source.read(b,off,len);
            if(n>0)active.next+=n;
            if(n<0)active.spec=null;
            return n;
        }catch(IOException e){active.drop();active=null;throw e;}
    }
    @Override public synchronized Uri getUri(){return active==null?null:active.source.getUri();}
    @Override public synchronized Map<String,List<String>> getResponseHeaders(){
        return active==null?Collections.emptyMap():active.source.getResponseHeaders();
    }
    @Override public synchronized void close(){
        if(active!=null && (active.spec==null || active.next==active.end))active.drop();
        active=null;
    }
    private synchronized void shutdown(){
        disposed=true;active=null;
        for(Cursor c:lanes)c.drop();
    }
}
