package vn.vela.tv;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static vn.vela.tv.HayFeed.*;

public class HayPlaybackTest {
    private static final Film FILM=new Film("pho-son-hai","Phó Sơn Hải",null,2025,1);
    private static String group(String label,int server,String... parts){
        StringBuilder s=new StringBuilder("<div class='source-container'><b>"+label+"</b><div>");
        for(String p:parts)s.append("<a href='/xem/pho-son-hai/"+p+"?sv="+server+"'>"+p+"</a>");
        return s.append("</div></div>").toString();
    }
    @Test public void sameEpisodeAcrossThreeServers(){
        String html="<a href='/xem/pho-son-hai/tap-99?sv=9'>Next</a>"+
            group("THUYẾT MINH #1",0,"tap-1","tap-2")+
            group("Thuyết Minh #2",1,"tap-01","tap-02","tap-10","tap-1-extra","full")+
            group("THUYẾT MINH #3",2,"tap-1")+
            group("LỒNG TIẾNG",3,"tap-01")+group("Vietsub",4,"tap-1");
        List<Episode> all=episodes(html,FILM,true);
        Episode wanted=preferred(all,null);
        assertEquals("tap-1",wanted.part);
        List<Episode> matches=mirrors(saved(wanted.href),all);
        assertEquals(3,matches.size());
        assertEquals("tap-01",matches.get(1).part);
        assertEquals(1,matches.get(0).lang);
        assertEquals("tap-2",following(all,matches.get(0)).part);
        assertEquals("tap-02",following(all,matches.get(1)).part);
        assertEquals(1,mirrors(all.get(all.size()-1),all).size());
        assertEquals(1,mirrors(saved(ROOT+"/xem/other/tap-1?sv=0"),all).size());
    }
    @Test public void publicPlayersStaySeparateFromManifests(){
        String frame="https://embed13.streamc.xyz/embed.php?hash=0123456789abcdef0123456789abcdef";
        String other="https://v2.streamvsmov.com/video/11111111-bbbb-cccc-aaaa-123456789abc";
        List<String> collected=new ArrayList<>();
        assertEquals("",stream("<iframe src='"+frame+"'></iframe><iframe data-src='"+other+"'></iframe>",collected));
        assertEquals(Arrays.asList(frame,other),collected);
        assertFalse(playerUrl(frame+"&next=evil"));
        assertFalse(playerUrl(frame.replace("streamc.xyz","streamc.xyz.invalid")));
        assertFalse(playerUrl(other.replace("https","http")));
        assertFalse(playerUrl(other+"/new"));
    }
    @Test public void singleDubbedMovie(){
        String movie="sieu-canh-khuyen";
        String page=ROOT+"/xem/"+movie+"/full?sv=0";
        String hls="https://v7.kkphimplayer261206.com/20260913/fixture/index.m3u8";
        String player="https://player.phimapi.com/player/?url="+hls;
        String html="<div class='player-frame'><iframe id='movie-iframe' src='"+player+"'></iframe></div>"+
            "<div class='source-container'>LỒNG TIẾNG <a href='"+page+"'>Full</a></div>";
        List<Episode> choices=episodes(html,new Film(movie,"Siêu Cảnh Khuyển",null,2025,2),true);
        assertEquals(1,choices.size());
        assertEquals(2,mirrors(saved(page),choices).get(0).lang);
        List<String> players=new ArrayList<>();
        assertEquals(hls,stream(html,players));
        assertEquals(Collections.singletonList(player),players);
        assertFalse(playerUrl(player+"&url=https://example.org/a.m3u8"));
        assertFalse(playerUrl(player.replace("261206.com","261206.com.invalid")));
        assertFalse(playerUrl(player.replace("player.phimapi.com","player.phimapi.com.invalid")));
    }
    @Test public void embeddedAndFallback(){
        assertEquals("",stream("<iframe src='https://example.org/embed.php?hash=123'></iframe>"));
        String src="https://a.kvp1226.com/fixture/index.m3u8";
        assertEquals(src,stream("<iframe src='https://player.phimapi.com/player/?url="+src+"'></iframe>"));
        assertEquals("",Core.episodeExcept("{}","fixture","tap-1",1,2025,src));
    }
    @Test public void postersOnNewReleaseRail(){
        for(String host:new String[]{"vsmov.com","team.vsmov.com","img.nguonc.com","phimimg.com"}){
            String url="https://"+host+"/storage/images/fixture.jpg";
            assertEquals(url,films("<a href='/phim/o' title='O'><img src='"+url+"'></a>").get(0).pic);
        }
        for(String bad:new String[]{"vsmov.com.evil.org","unknown.vsmov.com","vsmov.com@bad.org","img.nguonc.com.example.org"}){
            assertNull(films("<a href='/phim/o' title='O'><img src='https://"+bad+"/x.jpg'></a>").get(0).pic);
        }
    }
    @Test public void serverRotationAndLanguage(){
        String a="https://embed2.streamc.xyz/embed.php?hash=0123456789abcdef0123456789abcdef";
        String b="https://v9.streamvsmov.com/video/11111111-bbbb-cccc-aaaa-123456789abc";
        for(String frame:Arrays.asList(a,a.replace("embed2","embed1"),b,b.replace("v9.","v8."))){
            List<String> players=new ArrayList<>();
            assertEquals("",stream("<iframe data-src='"+frame+"'></iframe>",players));
            assertEquals(Collections.singletonList(frame),players);
        }
        for(String bad:Arrays.asList(a.replace("embed2","embed0"),a.replace("embed2","embed999"),
            b.replace("v9.","v9.test."),b.replace("v9.","v09."),b+"?redirect=evil",b.replace("/video/","/other/"))){
            assertFalse(playerUrl(bad));
        }
        List<Episode> server=episodes(group("THUYẾT MINH",0,"tap-1")+group("LỒNG TIẾNG",1,"tap-1"),FILM,true);
        assertEquals(server.get(1),preferred(server,server.get(0).href,2));
        assertNull(preferred(server,null,0));
    }
    @Test public void separateYearViewsAndEmptyResults(){
        String html="<a href='/phim/film' title='Film'><span class='movie-label'>Lồng Tiếng</span>"+
            "<div class='movie-meta-short'><span>2026</span><span>2021</span></div></a>";
        Film first=films(html).get(0);
        assertEquals(2026,first.year);
        assertEquals(2,first.lang);
        assertTrue(emptyPage("<div>Không tìm thấy phim phù hợp với bộ lọc.</div>"));
        assertFalse(emptyPage("<h1>Service unavailable</h1>"));
        String poster=detailPicture("<div class='poster-img-box'><img src='//phimimg.com/ok.webp'></div>",null);
        assertEquals("https://phimimg.com/ok.webp",poster);
    }
    @Test public void pagingKeepsUniqueTitles(){
        FilmPages pages=new FilmPages(ROOT+"/phim-moi",1);
        assertEquals(2,FilmPages.lastLink("<a href='/phim-moi?page=2'>Sau</a>",pages.base));
        assertEquals(1,pages.append(Collections.singletonList(FILM),2));
        assertEquals(ROOT+"/phim-moi?page=2",pages.url());
        Film fresh=new Film("next","Next",null,2026,2);
        assertEquals(1,pages.append(Arrays.asList(FILM,fresh),2));
        assertEquals(2,pages.items.size());
        assertTrue(pages.end);
    }
    @Test public void alternatePoster(){
        String html="<meta property='og:image' content='//team.vsmov.com/bad.jpg'>"+
            "<meta name='twitter:image' content='https://phimimg.com.invalid/ad.jpg'>"+
            "<div class='movie-poster'><img data-src='//phimimg.com/good.webp'></div>";
        assertEquals("https://phimimg.com/good.webp",detailPicture(html,"https://team.vsmov.com/bad.jpg"));
        assertEquals("https://team.vsmov.com/bad.jpg",detailPicture(html,""));
        assertNull(detailPicture("<meta property='og:image' content='https://other.example/ad.jpg'>",""));
    }
}
