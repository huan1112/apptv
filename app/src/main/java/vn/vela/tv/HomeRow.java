package vn.vela.tv;
import android.content.*;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.media.tv.TvContract.WatchNextPrograms;
import android.net.Uri;
import java.util.*;
import java.util.concurrent.*;

/** Puts unfinished films in the TV home screen's "continue watching" row. */
final class HomeRow {
    static final int MAX=6;
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    static List<History.Entry> pick(List<History.Entry> all){
        List<History.Entry> out=new ArrayList<>();
        for(History.Entry e:all)if(e.pos>0&&e.duration>e.pos&&out.size()<MAX)out.add(e);
        return out;
    }
    static void sync(Context c){
        Context app=c.getApplicationContext();
        List<History.Entry> films=Quick.settings(app).getBoolean("remember",true)?pick(History.read(app)):new ArrayList<>();
        // Phones and some boxes have no TV provider. The row is a convenience, never a reason to fail.
        worker.execute(()->{try{write(app,films);}catch(Exception ignored){}});
    }
    private static void write(Context c,List<History.Entry> films){
        ContentResolver r=c.getContentResolver();
        Map<String,long[]> rows=new HashMap<>();   // link -> {row id, last engagement, still shown}
        try(Cursor q=r.query(WatchNextPrograms.CONTENT_URI,new String[]{WatchNextPrograms._ID,WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID,
                WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,WatchNextPrograms.COLUMN_BROWSABLE},null,null,null)){
            if(q==null)return;
            while(q.moveToNext())rows.put(String.valueOf(q.getString(1)),new long[]{q.getLong(0),q.getLong(2),q.getInt(3)});
        }
        for(History.Entry e:films){
            long[] row=rows.remove(e.link);
            // Removed by the viewer and not watched since: leave it removed.
            if(row!=null&&row[2]==0&&e.stamp<=row[1])continue;
            Intent play=new Intent(c,Browser.class).setAction(Intent.ACTION_VIEW).putExtra("resume",e.link)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);
            ContentValues v=new ContentValues();
            v.put(WatchNextPrograms.COLUMN_TYPE,WatchNextPrograms.TYPE_MOVIE);
            v.put(WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE,WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE);
            v.put(WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID,e.link);
            v.put(WatchNextPrograms.COLUMN_TITLE,e.title);
            v.put(WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,e.stamp);
            v.put(WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS,(int)Math.min(Integer.MAX_VALUE,e.pos));
            v.put(WatchNextPrograms.COLUMN_DURATION_MILLIS,(int)Math.min(Integer.MAX_VALUE,e.duration));
            v.put(WatchNextPrograms.COLUMN_POSTER_ART_URI,"android.resource://"+c.getPackageName()+"/"+R.drawable.banner);
            v.put(WatchNextPrograms.COLUMN_INTENT_URI,play.toUri(Intent.URI_INTENT_SCHEME));
            if(row!=null&&row[2]!=0)r.update(TvContract.buildWatchNextProgramUri(row[0]),v,null,null);
            else{
                if(row!=null)r.delete(TvContract.buildWatchNextProgramUri(row[0]),null,null);
                r.insert(WatchNextPrograms.CONTENT_URI,v);
            }
        }
        // Finished or cleared films leave the row.
        for(long[] row:rows.values())r.delete(TvContract.buildWatchNextProgramUri(row[0]),null,null);
    }
}
