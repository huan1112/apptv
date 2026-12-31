package vn.vela.tv;

import java.util.*;
import java.util.regex.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;

final class HayFeed {
    static final String ROOT="https://tvhay.buzz";
    private static final String ID="([a-z0-9][a-z0-9_-]{0,179})";
    private static final Pattern MOVIE=Pattern.compile("/phim/"+ID+"/?");
    private static final Pattern WATCH=Pattern.compile("/xem/"+ID+"/"+ID+"(?:\\?sv=([0-9]{1,3}))?");
    private static final Pattern YEAR=Pattern.compile("\\b(19\\d\\d|20\\d\\d)\\b");
    static final class Film {
        final String id,name,pic;
        final int year,lang;
        Film(String i,String n,String p,int y,int l){id=i;name=n;pic=p;year=y;lang=l;}
        String page(){return ROOT+"/phim/"+id;}
    }
    static final class Episode {
        final String id,part,href,label;
        final int lang;
        Episode(String i,String p,String url,String l,int language){id=i;part=p;href=url;label=l;lang=language;}
        String title(){return part.equals("full")?"Full":part.replaceFirst("^tap-","Tập ");}
        public String toString(){return title()+"   ·   "+label;}
    }
    static String local(String url){return url.startsWith(ROOT+"/")?url.substring(ROOT.length()):url;}
    static int language(String label){
        String v=label.toLowerCase(Locale.ROOT);
        return v.contains("thuyết minh")?1:v.contains("lồng tiếng")?2:0;
    }
    static String track(int lang){return lang==1?"Thuyết minh":lang==2?"Lồng tiếng":"Bản phát";}
    // These two providers rotate numbered subdomains between episodes.
    // Match just the documented path shape, never arbitrary embedded sites.
    private static final Pattern PLAYER=Pattern.compile(
        "https://(?:embed[1-9][0-9]?\\.streamc\\.xyz/embed\\.php\\?hash=[a-fA-F0-9]{32}|v[1-9][0-9]?\\.streamvsmov\\.com/video/[a-fA-F0-9]{8}(?:-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12})");
    static boolean playerUrl(String url){
        if(url==null)return false;
        if(PLAYER.matcher(url).matches())return true;
        // Only allow the original public player with one validated media parameter.
        return (url.startsWith("https://player.phimapi.com/player/?url=")||
            url.startsWith("https://player.phimapi.com/player?url="))&&
            url.indexOf('&')<0&&url.indexOf('#')<0&&!Core.hayFrame(url).isEmpty();
    }
    static String stream(String html){return stream(html,null);}
    static String stream(String html,List<String> players){
        Document doc=Jsoup.parse(html,ROOT+"/");
        for(Element el:doc.select("iframe[src],iframe[data-src],iframe[data-lazy-src],video[src],video source[src]")){
            for(String field:new String[]{"data-src","data-lazy-src","src"}){
                if(!el.hasAttr(field))continue;
                String src=el.absUrl(field);
                if(players!=null&&el.tagName().equals("iframe")&&playerUrl(src)&&!players.contains(src)&&players.size()<4)
                    players.add(src);
                String result=el.tagName().equals("iframe")?Core.hayFrame(src):
                    Core.hayFrame(okhttp3.HttpUrl.get("https://player.phimapi.com/player/").newBuilder().addQueryParameter("url",src).build().toString());
                if(!result.isEmpty())return result;
            }
        }
        return "";
    }
    static String picture(Element image){
        if(image==null)return null;
        for(String field:new String[]{"data-src","data-original","data-lazy-src","data-srcset","srcset","src","content"}){
            String src=image.attr(field).trim();
            if(src.isEmpty())continue;
            if(field.endsWith("srcset"))src=src.split("[,\\s]",2)[0];
            if(src.startsWith("//"))src="https:"+src;
            else if(src.startsWith("/"))src=ROOT+src;
            if(src.matches("https://(?:(?:team\\.)?vsmov\\.com|img\\.nguonc\\.com|tvhay\\.buzz|phimimg\\.com|img\\.phimapi\\.com)/[^\\s]{1,512}"))return src;
        }
        return null;
    }
    static String detailPicture(String html,String failed){
        Document doc=Jsoup.parse(html);
        for(Element tag:doc.select("meta[property=og:image],meta[name=twitter:image],.poster-img-box img,.movie-poster img,.poster img")){
            String url=picture(tag);
            if(url!=null&&!url.equals(failed))return url;
        }
        return null;
    }
    static List<Film> films(String html){
        Map<String,Film> films=new LinkedHashMap<>();
        for(Element a:Jsoup.parse(html).select("a[href][title]")){
            Matcher m=MOVIE.matcher(local(a.attr("href")));
            String name=a.attr("title").trim();
            if(!m.matches()||name.isEmpty()||name.length()>240)continue;
            Element img=a.selectFirst("img");
            String pic=picture(img);
            if(pic==null)pic=picture(a.selectFirst("source"));
            Element badge=a.selectFirst(".movie-label"),date=a.selectFirst(".movie-meta-short > span");
            String body=badge==null?a.text():badge.text();
            Matcher years=YEAR.matcher(date==null?a.text():date.text());
            int year=years.find()?Integer.parseInt(years.group()):0;
            String id=m.group(1);
            Film prior=films.get(id);
            if(prior!=null){
                if(prior.pic==null&&pic!=null)films.put(id,new Film(id,prior.name,pic,prior.year>0?prior.year:year,prior.lang>0?prior.lang:language(body)));
                continue;
            }
            films.put(id,new Film(id,name,pic,year,language(body)));
            if(films.size()>=100)break;
        }
        return new ArrayList<>(films.values());
    }
    static boolean emptyPage(String html){
        return Jsoup.parse(html).text().toLowerCase(Locale.ROOT).contains("không tìm thấy phim phù hợp");
    }
    static String latest(String html){
        org.json.JSONArray cards=new org.json.JSONArray();
        for(Film f:films(html)){
            if(f.lang!=1)continue;
            cards.put(new org.json.JSONArray().put(f.id).put(f.name).put(f.pic==null?"":f.pic).put(f.year));
        }
        return Core.shelf(cards.toString());
    }
    // Server 1 may call the same episode tap-1 and server 2 tap-01.
    // Never coerce specials, decimal parts or a whole movie into numbered episodes.
    private static String partKey(String part){
        return part.matches("tap-[0-9]{1,6}")?"tap-"+Integer.parseInt(part.substring(4)):part;
    }
    static List<Episode> mirrors(Episode wanted,List<Episode> choices){
        int lang=wanted.lang;
        for(Episode option:choices)if(option.href.equals(wanted.href)){
            if(lang!=0&&option.lang!=lang)return Collections.singletonList(wanted);
            lang=option.lang;break;
        }
        List<Episode> result=new ArrayList<>();
        result.add(new Episode(wanted.id,wanted.part,wanted.href,wanted.label,lang));
        if(lang==0)return result;
        String key=partKey(wanted.part);
        for(Episode e:choices){
            if(result.size()==4)break;
            if(e.lang==lang&&e.id.equals(wanted.id)&&!e.href.equals(wanted.href)&&partKey(e.part).equals(key))result.add(e);
        }
        return result;
    }
    static Episode following(List<Episode> options,Episode current){
        if(!current.part.matches("tap-[0-9]{1,6}"))return null;
        int target=Integer.parseInt(current.part.substring(4))+1;
        String server=current.href.substring(current.href.indexOf('?')<0?current.href.length():current.href.indexOf('?'));
        for(Episode e:options){
            if(e.id.equals(current.id)&&e.lang==current.lang&&e.part.matches("tap-[0-9]{1,6}")&&
               Integer.parseInt(e.part.substring(4))==target&&
               (server.isEmpty()?!e.href.contains("?"):e.href.endsWith(server)))return e;
        }
        return null;
    }
    static Episode preferred(List<Episode> options,String previous){
        return preferred(options,previous,1);
    }
    static Episode preferred(List<Episode> options,String previous,int lang){
        if(lang!=1&&lang!=2)return null;
        Episode first=null,opening=null;
        for(Episode e:options){
            if(e.lang!=lang)continue;
            if(e.href.equals(previous))return e;
            if(first==null)first=e;
            if(opening==null&&(e.part.equals("full")||e.part.matches("tap-0*1")))opening=e;
        }
        return opening==null?first:opening;
    }
    static List<Episode> episodes(String html,Film f){return episodes(html,f,false);}
    static List<Episode> episodes(String html,Film f,boolean preferGroups){
        Map<String,Episode> parts=new LinkedHashMap<>();
        Document doc=Jsoup.parse(html);
        Map<Element,String> labels=new IdentityHashMap<>();
        Set<String> grouped=new HashSet<>();
        for(Element a:doc.select("a[href]")){
            String path=local(a.attr("href"));Matcher m=WATCH.matcher(path);
            if(!m.matches()||!m.group(1).equals(f.id))continue;
            Element box=a.closest(".source-container");
            if(box!=null)grouped.add(path);
            String label=box==null?"":labels.computeIfAbsent(box,b->{
                Element heading=b.clone();
                heading.select("a[href]").remove();
                return heading.text().trim();
            });
            if(label.length()>60)label="";
            int lang=box==null?f.lang:language(label);
            if(label.isEmpty())label=track(lang);
            Episode ep=new Episode(f.id,m.group(2),ROOT+path,label,lang);
            if(box!=null||!parts.containsKey(path))parts.put(path,ep);
            if(parts.size()==3000)break;
        }
        if(preferGroups&&!grouped.isEmpty())parts.keySet().retainAll(grouped);
        return new ArrayList<>(parts.values());
    }
    static Episode saved(String url){
        if(url==null||!url.startsWith(ROOT+"/xem/"))return null;
        Matcher m=WATCH.matcher(local(url));
        return m.matches()?new Episode(m.group(1),m.group(2),url,"Bản phát",0):null;
    }
}
