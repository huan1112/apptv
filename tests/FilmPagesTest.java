package vn.vela.tv;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import static vn.vela.tv.HayFeed.*;

public class FilmPagesTest {
    @Test public void pages(){
        FilmPages pages=new FilmPages(ROOT+"/phim-moi",1);
        assertEquals(ROOT+"/phim-moi",pages.url());
        String nav="<a href='/phim-moi?page=3'>3</a><a href='/phim-moi?page=159'>159</a>"+
            "<a href='https://example.org/?page=999'>Ad</a>";
        assertEquals(159,FilmPages.lastLink(nav,pages.base));
        int count=0;
        for(int p=1;p<=159;p++){
            assertEquals(p==1?pages.base:pages.base+"?page="+p,pages.url());
            assertFalse(pages.end);
            List<Film> batch=new ArrayList<>();
            if(p>1)batch.add(pages.items.get(count-1));
            for(int i=0;i<81;i++)batch.add(new Film(p+"-"+i,"Title",null,0,1));
            assertEquals(81,pages.append(batch,159));
            count+=81;
        }
        assertTrue(pages.end);
        assertEquals(12879,pages.items.size());
    }
    @Test public void searchAndRepeat(){
        String q=ROOT+"/?view=tim-kiem&keyword=Gia+Nghiep";
        FilmPages pages=new FilmPages(q,1);
        assertEquals(4,FilmPages.lastLink("<a href='?page=4&amp;keyword=xyz'>4</a>",q));
        List<Film> titles=films("<a title='A' href='/phim/a'>A</a>");
        assertEquals(1,pages.append(titles,0));
        assertEquals(q+"&page=2",pages.url());
        assertEquals(0,pages.append(titles,0));
        assertTrue(pages.end);
    }
}
