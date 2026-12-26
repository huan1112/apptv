package vn.vela.tv;
import java.util.regex.*;

/** Stable address of a film opened under "Tài khoản", for history. Holds the file id only, never a token. */
final class CloudRef {
    private static final Pattern LINK=Pattern.compile("https://vela\\.invalid/(drive|onedrive)/([A-Za-z0-9!._~-]{1,400})");
    final boolean google;final String id;
    private CloudRef(boolean google,String id){this.google=google;this.id=id;}
    static CloudRef parse(String link){
        if(link==null)return null;
        Matcher m=LINK.matcher(link);
        return m.matches()?new CloudRef(m.group(1).equals("drive"),m.group(2)):null;
    }
    static String link(boolean google,String id){
        String s="https://vela.invalid/"+(google?"drive/":"onedrive/")+id;
        return parse(s)==null?null:s;
    }
}
