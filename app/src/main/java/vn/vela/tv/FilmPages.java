package vn.vela.tv;

import java.util.*;
import java.util.regex.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import static vn.vela.tv.HayFeed.*;

/** Keep only unique titles, never retain a page's markup or a bitmap. */
final class FilmPages {
    final String base;
    final List<Film> items=new ArrayList<>();
    private final Set<String> seen=new HashSet<>();
    int loaded;
    boolean end;
    FilmPages(String base,int first){this.base=base;loaded=first-1;}
    String url(){
        return loaded==0?base:base+(base.contains("?")?"&":"?")+"page="+(loaded+1);
    }
    static final Pattern PAGE=Pattern.compile("[?&]page=(\\d{1,6})(?=&|#|$)");
    static int lastLink(String html,String base){
        int max=0;
        String path=local(base).split("[?]",2)[0];
        for(Element link:Jsoup.parse(html).select("a[href]")){
            String href=local(link.attr("href"));
            if(!href.startsWith("?")&&!href.startsWith(path+"?"))continue;
            Matcher m=PAGE.matcher(href);
            if(m.find())max=Math.max(max,Integer.parseInt(m.group(1)));
        }
        return max;
    }
    int append(List<Film> batch,int last){
        int before=items.size();
        for(Film f:batch)if(seen.add(f.id))items.add(f);
        int count=items.size()-before;
        if(count>0)loaded++;
        end=count==0||(last>0&&last<=loaded);
        return count;
    }
}
