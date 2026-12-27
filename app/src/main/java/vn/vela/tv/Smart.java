package vn.vela.tv;
import java.util.*;
final class Smart {
    final String query,base;
    final int flags;
    Smart(String line){
        String[] p=line.split("\t",-1);query=p[0];base=p.length>1?p[1]:query;flags=p.length>2?Integer.parseInt(p[2]):0;
    }
    static String safe(String s){return s.replace('\n',' ').replace('\r',' ');}
    static Smart of(String s){return new Smart(Core.catalog(safe(s)));}
    static List<Smart> batch(List<PublicDrive> rows){
        ArrayList<Smart> out=new ArrayList<>(rows.size());
        StringBuilder raw=new StringBuilder();
        for(PublicDrive f:rows){
            if(raw.length()>64000){flush(raw,out);raw.setLength(0);}
            String title=safe(f.title);
            int end=Math.min(4096,title.length());
            if(end>0&&Character.isHighSurrogate(title.charAt(end-1)))end--;
            raw.append(title,0,end).append('\n');
        }
        flush(raw,out);return out;
    }
    static void flush(StringBuilder raw,List<Smart> out){
        if(raw.length()==0)return;
        raw.setLength(raw.length()-1);
        for(String line:Core.catalog(raw.toString()).split("\n"))out.add(new Smart(line));
    }
    String badge(){
        return ((flags&1)>0?"4K ":(flags&8)>0?"1080p ":"")+((flags&2)>0?"HDR ":"")+((flags&4)>0?"Remux ":"");
    }
    String movie(){
        return base.replaceFirst(" (?:19\\d\\d|20\\d\\d|s\\d{1,2}e\\d+|tap \\d+|episode \\d+)(?: |$).*","").trim();
    }
    boolean matches(String words){
        for(String w:words.split(" "))if(!query.contains(w))return false;
        return true;
    }
}
