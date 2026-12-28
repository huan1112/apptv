package vn.vela.tv;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;
import java.util.regex.Pattern;
import org.json.*;

/** The last failures, kept on the TV so they can be photographed. Addresses are cut to the host name. */
final class ErrorLog {
    static final int LIMIT=20;
    private static final Pattern ADDRESS=Pattern.compile(
        "(?i)\\b(?:https?|smb|rtsp|rtmp)://(?:[^/\\s@]*@)?([^/\\s?#:\"'()]+)(?::\\d+)?[^\\s\"'()]*");
    static String scrub(String text){
        if(text==null)return "";
        String clean=ADDRESS.matcher(text).replaceAll("$1").trim();
        return clean.length()>600?clean.substring(0,600):clean;
    }
    /** Newest first. The same failure again only moves its time, so retries do not push older ones out. */
    static String add(String old,long time,String version,String where,String message){
        String text=scrub(message);
        JSONArray out=new JSONArray();
        out.put(new JSONArray().put(time).put(version).put(where).put(text));
        for(JSONArray row:rows(old)){
            if(out.length()>=LIMIT)break;
            if(out.length()==1&&row.optString(2).equals(where)&&row.optString(3).equals(text))continue;
            out.put(row);
        }
        return out.toString();
    }
    static List<JSONArray> rows(String json){
        ArrayList<JSONArray> list=new ArrayList<>();
        try{
            JSONArray all=new JSONArray(json);
            for(int i=0;i<all.length()&&list.size()<LIMIT;i++){
                JSONArray row=all.optJSONArray(i);
                if(row!=null&&row.length()==4)list.add(row);
            }
        }catch(JSONException ignored){}
        return list;
    }
    /** Where a crash happened, short enough to read on one screen. */
    static String trace(Throwable e){
        StringBuilder b=new StringBuilder();
        Throwable root=e;while(root.getCause()!=null&&root.getCause()!=root)root=root.getCause();
        b.append(root.getClass().getName());
        if(root.getMessage()!=null)b.append(": ").append(root.getMessage());
        int shown=0;
        for(StackTraceElement s:root.getStackTrace()){
            if(shown<4&&(shown==0||s.getClassName().startsWith("vn.vela."))){
                b.append("\n  ").append(s.getClassName()).append('.').append(s.getMethodName()).append(':').append(s.getLineNumber());shown++;
            }
        }
        return b.toString();
    }
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("errors",0);}
    static synchronized void add(Context c,String where,String message){
        String version="?";
        try{version=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception ignored){}
        // commit, not apply: a crash ends the process right after this.
        prefs(c).edit().putString("items",add(prefs(c).getString("items","[]"),System.currentTimeMillis(),version,where,message)).commit();
    }
    static List<JSONArray> read(Context c){return rows(prefs(c).getString("items","[]"));}
    static void clear(Context c){prefs(c).edit().remove("items").apply();}
}
