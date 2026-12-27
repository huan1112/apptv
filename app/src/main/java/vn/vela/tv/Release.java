package vn.vela.tv;

import java.util.Locale;
import java.util.regex.*;
import java.net.URI;
import org.json.*;

final class Release {
    static final String DEFAULT="huan1112/apptv";
    static final Pattern REPO=Pattern.compile("^(?:https://github\\.com/)?([a-z0-9][a-z0-9-]{0,38})/([a-z0-9_.-]{1,100})(?:/releases(?:/latest)?)?/?$",Pattern.CASE_INSENSITIVE);
    static String repo(String input){
        Matcher m=REPO.matcher(input.trim());
        if(!m.matches())return null;
        String name=m.group(2).replaceFirst("\\.git$","");
        return name.isEmpty()||name.equals(".")||name.equals("..")?null:m.group(1)+"/"+name;
    }
    static long rank(String s){
        if(!s.matches("[0-9]{1,5}\\.[0-9]{1,5}(\\.[0-9]{1,5})?"))return -1;
        String[] parts=s.split("\\.");
        return Long.parseLong(parts[0])*10000000000L+Long.parseLong(parts[1])*100000L+(parts.length==3?Long.parseLong(parts[2]):0);
    }
    String version,url,digest;
    long size;
    static Release from(String repository,String json,String abi)throws Exception{
        JSONObject data=new JSONObject(json);
        if(data.optBoolean("prerelease")||data.optBoolean("draft"))throw new IllegalArgumentException();
        String tag=data.getString("tag_name"),version=tag.replaceFirst("^[vV]","");
        if(rank(version)<0)throw new IllegalArgumentException();
        String suffix=abi.equals("lite")?"-Lite":abi.equals("arm64-v8a")?"-ARM64":abi.equals("armeabi-v7a")?"-ARM32":"";
        JSONArray files=data.getJSONArray("assets");
        for(String kind:new String[]{suffix,""})for(int i=0;i<files.length();i++){
            JSONObject f=files.getJSONObject(i);
            String filename="VelaTV-"+version+kind+".apk";
            if(!filename.equals(f.getString("name")))continue;
            Release r=new Release();r.version=version;r.url=f.getString("browser_download_url");
            if(!r.url.equalsIgnoreCase("https://github.com/"+repository+"/releases/download/"+tag+"/"+filename))throw new IllegalArgumentException();
            r.size=f.getLong("size");r.digest=f.optString("digest","").toLowerCase(Locale.ROOT);
            if(r.size<1||r.size>160L*1024*1024||!r.digest.matches("sha256:[0-9a-f]{64}"))throw new IllegalArgumentException();
            return r;
        }
        throw new IllegalArgumentException();
    }
}
