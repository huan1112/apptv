package vn.vela.tv;
import java.util.*;
import java.util.regex.*;
final class Episodes {
    static final Pattern NUMBER=Pattern.compile("(?iu)(?:tập|tap|episode|ep\\.?|(?:s\\d{1,3})?e|^)[ ._-]*(\\d{1,5})(?![0-9kK])");
    static String group(String name){
        Matcher m=NUMBER.matcher(name);
        if(!m.find())return null;
        return name.substring(0,m.start(1)).toLowerCase(Locale.ROOT).trim();
    }
    static int index(String name){
        Matcher m=NUMBER.matcher(name);return m.find()?Integer.parseInt(m.group(1)):-1;
    }
    static PublicDrive next(List<PublicDrive> list,PublicDrive current){
        int num=index(current.title);if(num<0)return null;
        PublicDrive found=null;
        for(PublicDrive f:list)if(!f.folder&&index(f.title)==num+1&&group(current.title).equals(group(f.title))){
            if(found!=null)return null;
            found=f;
        }
        return found;
    }
    static int stride(int repeat){return repeat>=18?60:repeat>=7?30:10;}
    static int bufferSeconds(long network,long media,boolean steady){
        if(steady)return 30;
        if(network<=0||media<=0)return 16;
        return network<media*1.4?30:network<media*2.5?18:12;
    }
}
