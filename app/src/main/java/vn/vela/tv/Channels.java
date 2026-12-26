package vn.vela.tv;
final class Channels {
    static final String[] names={"VTV1","VTV2","VTV3","VTV4","VTV5","VTV7","VTV8","VTV9","HTV2","HTV3","HTV7","HTV9","THVL1","THVL2","VTV10 · Cần Thơ","VTV5 Tây Nam Bộ","VTV5 Tây Nguyên","HTV Thể Thao"};
    static final String[] slugs={"vtv1","vtv2","vtv3","vtv4","vtv5","vtv7","vtv8","vtv9","htv2","htv3","htv7","htv9","thvl1","thvl2","vtvct","vtv5-tay-nam-bo","vtv5-tay-nguyen","htvthethao"};
    static String url(int i){
        String id=slugs[i];
        if(id.startsWith("htv")){
            String slug=id.equals("htvthethao")?"htv-the-thao":id.equals("htv2")?"vie-channel-htv2-hd":id.equals("htv3")?id:id+"-hd";
            return "https://vieon.vn/truyen-hinh-truc-tuyen/"+slug+"/";
        }
        if(id.startsWith("thvl"))return "https://www.thvli.vn/live/"+id;
        return "https://vtv.vn/truyen-hinh-truc-tuyen/"+(id.equals("vtvct")?"vtv-can-tho":id)+".htm";
    }
    static String stream(int i){
        String id=slugs[i];
        if(id.contains("-"))return "https://live.fptplay53.net/live/media/"+(id.endsWith("nam-bo")?"vtv5tnb":"vtv5tn")+"/live-hls-avc/index.m3u8";
        if(id.equals("htvthethao"))return "https://live.fptplay53.net/live/media/htvthethao/live247-hls-avc/index.m3u8";
        if(id.startsWith("vtv"))return "https://vtvgolive-failover.vtvdigital.vn/vtvgo/"+id+"-manifest.m3u8";
        if(id.equals("htv3"))return "https://live.fptplay53.net/epzhd1/htv3_hls.smil/chunklist.m3u8";
        return "https://e2.endpoint.cdn.sctvonline.vn/hls/"+id+"/index.m3u8";
    }
    static int shift(int i,int step){return Math.floorMod(i+step,names.length);}
}
