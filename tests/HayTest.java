package vn.vela.tv;
import java.util.*;
class HayTest {
    static void ok(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args){
        List<HayFeed.Film> films=HayFeed.films("<a href='/phim/o' title='O'>Thuyết Minh Full 2026</a>"+
            "<a href='/phim/o' title='dup'>Other</a><a href='https://tvhay.buzz.invalid/phim/evil' title='bad'>Ad</a>");
        ok(films.size()==1&&films.get(0).year==2026&&films.get(0).lang==1);
        List<HayFeed.Episode> links=HayFeed.episodes("<a href='/xem/o/full?sv=0'>Xem phim</a>"+
            "<div class='source-container'>LỒNG TIẾNG <div><a href='/xem/o/tap-2?sv=3'>2</a></div></div>"+
            "<a href='/xem/other/full?sv=0'>advert</a>",films.get(0));
        ok(links.size()==2&&links.get(1).lang==2);
        ok(HayFeed.saved("https://tvhay.buzz/xem/su-thi-odyssey/full?sv=0").part.equals("full"));
        ok(HayFeed.saved("https://tvhay.buzz/xem/o/full?sv=0&redirect=evil")==null);
        ok(HayFeed.saved("https://tvhay.buzz.invalid/xem/o/full")==null);
        ok(Core.hayFrame("https://player.phimapi.com/player/?url=https://a.kvp1226.com/fixture/index.m3u8").equals("https://a.kvp1226.com/fixture/index.m3u8"));
        ok(Core.shelf("[[\"a\",\"Mới\"],[\"a\",\"Cũ\"]]").equals("[[\"a\",\"Mới\"]]"));
        ok(HayFeed.films("<a href='/phim/a' title='A'><img data-src='data:x' data-original='//team.vsmov.com/a.jpg'></a>").get(0).pic.equals("https://team.vsmov.com/a.jpg"));
        String fresh=HayFeed.latest("<a href='/phim/a' title='A'>Vietsub</a>"+
            "<a href='/phim/b' title='B'><img data-src='https://team.vsmov.com/b.jpg'>Thuyết Minh 2026</a>"+
            "<a href='/phim/c' title='C'>Lồng tiếng</a>");
        ok(fresh.equals("[[\"b\",\"B\",\"https://team.vsmov.com/b.jpg\",2026]]"));
        List<HayFeed.Episode> series=HayFeed.episodes("<div class='source-container'>Thuyết Minh "+
            "<a href='/xem/o/tap-3?sv=0'>3</a> <a href='/xem/o/tap-1?sv=0'>1</a></div>",films.get(0));
        HayFeed.Episode two=new HayFeed.Episode("o","tap-2",HayFeed.ROOT+"/xem/o/tap-2?sv=0","Thuyết minh",1);
        ok(HayFeed.following(series,two)==series.get(0));
        ok(HayFeed.following(series,series.get(1))==null);
        ok(HayFeed.following(series,new HayFeed.Episode("o","tap-2",two.href+"1","Thuyết minh",1))==null);
        ok(HayFeed.preferred(series,null).part.equals("tap-1"));
        ok(HayFeed.preferred(series,series.get(0).href).part.equals("tap-3"));
        ok(HayFeed.preferred(links,null).part.equals("full"));
        ok(HayFeed.preferred(links.subList(1,2),null)==null);
        ok(Core.episode("{}","o","full",1,2026).isEmpty());
    }
}
