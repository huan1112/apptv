package vn.vela.tv;
import org.junit.Test;
import static org.junit.Assert.*;
import org.json.JSONArray;

public class VisitsTest {
    @Test public void sensitiveLinks(){
        assertNull(WebVisits.clean("https://accounts.google.com/signin"));
        assertNull(WebVisits.clean("https://example.org/?access_token=abc"));
        assertNull(WebVisits.clean("https://example.org/file?X-Goog-Signature=abc"));
        assertNull(WebVisits.clean("https://user:pass@example.org/"));
        assertNull(WebVisits.clean("https://example.org/abc.m3u8"));
        assertEquals("https://example.org/?q=film",WebVisits.clean("https://example.org/?q=film&utm_id=1#frag"));
    }
    @Test public void recentAndRemove()throws Exception{
        JSONArray rows=new JSONArray();
        for(int n=0;n<155;n++)rows=WebVisits.merge(rows,"https://example.org/"+n,"film",n);
        assertEquals(150,rows.length());
        rows=WebVisits.merge(rows,"https://example.org/15","Updated",200);
        assertEquals("Updated",rows.getJSONArray(0).getString(1));
        assertEquals(150,rows.length());
        assertEquals(149,WebVisits.merge(rows,"https://example.org/15",null,0).length());
    }
    @Test public void embedded(){
        String hls="https://a.kvp1226.com/sample/index.m3u8";
        assertEquals(hls,HayFeed.stream("<iframe src='about:blank' data-src='//player.phimapi.com/player?url="+hls+"'></iframe>"));
        assertEquals(hls,HayFeed.stream("<video><source src='"+hls+"'></video>"));
        assertEquals("",HayFeed.stream("<iframe src='https://example.org/?url="+hls+"'></iframe>"));
    }
}