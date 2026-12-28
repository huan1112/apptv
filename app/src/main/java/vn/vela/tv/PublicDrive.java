package vn.vela.tv;

import java.util.*;
import java.util.regex.*;
import java.net.URI;

/** Anonymous public links only. Never run page scripts. */
final class PublicDrive {
    private static final String ID="[A-Za-z0-9_-]{10,160}";
    private static final Pattern DIR=Pattern.compile("^/drive/(?:u/[0-9]+/)?(?:mobile/)?folders/(?:("+ID+")/)*("+ID+")/?$");
    private static final Pattern FILE=Pattern.compile("^/(?:drive/)?(?:u/[0-9]+/)?file/(?:u/[0-9]+/)?d/("+ID+")(?:/(?:view|preview|edit|mobilebasic))?/?$");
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
            String value=text.trim();
            if(value.startsWith("drive.google.com/"))value="https://"+value;
            URI u=URI.create(value);
            if(!"https".equalsIgnoreCase(u.getScheme())||!"drive.google.com".equalsIgnoreCase(u.getHost())
                || u.getRawUserInfo()!=null || (u.getPort()!=-1&&u.getPort()!=443))return null;
            String key=param(u,"resourcekey"),path=u.getRawPath();
            Matcher d=DIR.matcher(path),f=FILE.matcher(path);
            if(d.matches())return new PublicDrive(d.group(2),key,"Thư mục Drive",true);
            if(f.matches())return new PublicDrive(f.group(1),key,"Video Drive",false);
            if(path.matches("/(?:drive/)?(?:u/[0-9]+/)?(?:open|uc|download)/?")){
                String id=param(u,"id");
                if(id.matches(ID))return new PublicDrive(id,key,"Video Drive",false);
            }
        }catch(IllegalArgumentException ignored){}
        return null;
    }
    static PublicDrive input(String text){
        PublicDrive direct=parse(text);
        if(direct!=null||text==null)return direct;
        Matcher link=Pattern.compile("(?i)(?:^|\\s)(?:https://)?drive\\.google\\.com/[^\\s<>]+").matcher(text);
        if(!link.find())return null;
        String url=link.group().trim().replaceAll("[).,;]+$","");
        return link.find()?null:parse(url);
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
    // Only accept the Drive confirmation form for the requested file.
    String confirmation(String page){
        org.jsoup.nodes.Element form=org.jsoup.Jsoup.parse(page).selectFirst("form#download-form");
        if(form==null||!form.attr("method").equalsIgnoreCase("get"))return null;
        String action=form.attr("action");
        if(!action.equals("/download")&&!action.equals("https://drive.usercontent.google.com/download"))return null;
        Map<String,String> fields=new HashMap<>();
        for(org.jsoup.nodes.Element in:form.select("input[type=hidden][name]")){
            String k=in.attr("name"),v=in.attr("value");
            if(!Arrays.asList("id","export","confirm","uuid","at").contains(k))continue;
            if(v.isEmpty()||v.length()>2048||fields.put(k,v)!=null)return null;
        }
        if(!id.equals(fields.get("id"))||!"download".equals(fields.get("export"))||!fields.containsKey("confirm"))return null;
        okhttp3.HttpUrl.Builder url=okhttp3.HttpUrl.get(download()).newBuilder();
        for(String k:Arrays.asList("confirm","uuid","at"))if(fields.containsKey(k))url.addQueryParameter(k,fields.get(k));
        return url.build().toString();
    }
    /** The heading of a page Google sent instead of a file, to tell the viewer why. */
    static String pageTitle(String page){
        Matcher m=Pattern.compile("<title[^>]*>([^<]{1,120})</title>",Pattern.CASE_INSENSITIVE).matcher(page);
        return m.find()?m.group(1).replaceAll("\\s+"," ").trim():"";
    }
    /** Plain words for Google's download-limit page; null for any other page. */
    static String limit(String title){
        String s=title.trim().toLowerCase(Locale.ROOT);
        if(s.equals("google drive - quota exceeded")||s.equals("drive - quota exceeded"))
            return "Drive báo tạm hết lượt tải bản gốc. Hãy thử lại sau.";
        return Signal.refusal(title);
    }
    @Override public String toString(){return (folder?"▸  ":"▶  ")+title;}
}
