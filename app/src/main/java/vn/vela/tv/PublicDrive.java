package vn.vela.tv;

import java.util.*;
import java.util.regex.*;
import java.net.URI;

/** Anonymous public links only. Never run page scripts. */
final class PublicDrive {
    private static final String ID="[A-Za-z0-9_-]{10,160}";
    private static final Pattern DIR=Pattern.compile("^/drive/(?:u/[0-9]+/)?(?:mobile/)?folders/(?:("+ID+")/)*("+ID+")/?$");
    private static final Pattern FILE=Pattern.compile("^/file/(?:u/[0-9]+/)?d/("+ID+")(?:/(?:view|preview|edit))?/?$");
    final String id,key,title;
    final boolean folder;
    PublicDrive(String id,String key,String title,boolean folder){
        this.id=id;this.key=key;this.title=title;this.folder=folder;
    }
    private static String param(URI u,String name){
        if(u.getRawQuery()!=null)for(String p:u.getRawQuery().split("&")){
            if(p.startsWith(name+"=")){
                String value=p.substring(name.length()+1);
                if(value.matches("[A-Za-z0-9_-]{1,180}"))return value;
            }
        }
        return "";
    }
    static PublicDrive parse(String text){
        if(text==null)return null;
        try{
            URI u=URI.create(text);
            if(!"https".equalsIgnoreCase(u.getScheme())||!"drive.google.com".equalsIgnoreCase(u.getHost())
                || u.getRawUserInfo()!=null || (u.getPort()!=-1&&u.getPort()!=443))return null;
            String key=param(u,"resourcekey"),path=u.getRawPath();
            Matcher d=DIR.matcher(path),f=FILE.matcher(path);
            if(d.matches())return new PublicDrive(d.group(2),key,"Thư mục Drive",true);
            if(f.matches())return new PublicDrive(f.group(1),key,"Video Drive",false);
            if(path.equals("/open")||path.equals("/uc")){
                String id=param(u,"id");
                if(id.matches(ID))return new PublicDrive(id,key,"Video Drive",false);
            }
        }catch(IllegalArgumentException ignored){}
        return null;
    }
    static PublicDrive shared(String link,String expectedId){
        if(link==null)return null;
        PublicDrive file=parse(link);
        return file!=null&&!file.folder&&file.id.equals(expectedId)?file:null;
    }
    String resourceHeader(){return key.isEmpty()?"":id+"/"+key;}
    String page(){return "https://drive.google.com/"+(folder?"drive/folders/"+id:"file/d/"+id+"/view")
        +"?usp=sharing"+(key.isEmpty()?"":"&resourcekey="+key);}
    /** Google's own player. Still works for many files whose download quota is used up. */
    String preview(){return "https://drive.google.com/file/d/"+id+"/preview"+(key.isEmpty()?"":"?resourcekey="+key);}
    String download(){return "https://drive.usercontent.google.com/download?id="+id+"&export=download"
        +(key.isEmpty()?"":"&resourcekey="+key);}
    private static String attr(String html,String name){
        Matcher m=Pattern.compile("\\s"+name+"\\s*=\\s*['\"]([^'\"]*)['\"]",Pattern.CASE_INSENSITIVE).matcher(html);
        return m.find()?m.group(1):"";
    }
    // Follow only Google's displayed GET form for this exact file after explicit consent.
    String confirmation(String page){
        Matcher form=Pattern.compile("<form\\b[^>]*>",Pattern.CASE_INSENSITIVE).matcher(page);
        while(form.find()){
            String tag=form.group();
            if(!attr(tag,"id").equals("download-form") || !attr(tag,"method").equalsIgnoreCase("get") ||
               !attr(tag,"action").equals("https://drive.usercontent.google.com/download"))continue;
            int end=page.indexOf("</form>",form.end());if(end<0)return null;
            Matcher fields=Pattern.compile("<input\\b[^>]*>",Pattern.CASE_INSENSITIVE).matcher(page.substring(form.end(),end));
            Map<String,String> values=new HashMap<>();
            while(fields.find()){
                String t=fields.group(),v=attr(t,"value");
                // Google's "at" token carries a colon. Dropping it brings the warning page back instead of the film.
                if(attr(t,"type").equalsIgnoreCase("hidden") && v.matches("[A-Za-z0-9_:.-]{1,240}"))
                    values.put(attr(t,"name"),v);
            }
            if(!id.equals(values.get("id")) || !"download".equals(values.get("export")) || !values.containsKey("confirm"))return null;
            StringBuilder result=new StringBuilder(download());
            for(String k:Arrays.asList("confirm","uuid","at"))if(values.containsKey(k))
                result.append("&").append(k).append("=").append(values.get(k).replace(":","%3A"));
            return result.toString();
        }
        return null;
    }
    /** The heading of a page Google sent instead of a file, to tell the viewer why. */
    static String pageTitle(String page){
        Matcher m=Pattern.compile("<title[^>]*>([^<]{1,120})</title>",Pattern.CASE_INSENSITIVE).matcher(page);
        return m.find()?m.group(1).replaceAll("\\s+"," ").trim():"";
    }
    /** Plain words for Google's download-limit page; null for any other page. */
    static String limit(String title){
        return title.toLowerCase(Locale.ROOT).contains("quota exceeded")
            ?"Google báo phim này tạm hết lượt tải vì nhiều người xem. Hãy thử lại sau, có thể tới 24 giờ, hoặc xem bằng Trình phát Drive.":null;
    }
    @Override public String toString(){return (folder?"▸  ":"▶  ")+title;}
}
