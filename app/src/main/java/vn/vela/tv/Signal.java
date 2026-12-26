package vn.vela.tv;
import androidx.media3.common.C;
final class Signal {
    static String picture(String mime,String codec,int transfer){
        if("video/dolby-vision".equals(mime)||(codec!=null && codec.matches("(?i)(dvhe|dvh1|dvav|dva1|dav1).*")))return "Dolby Vision";
        if(transfer==C.COLOR_TRANSFER_ST2084)return "HDR · PQ";
        if(transfer==C.COLOR_TRANSFER_HLG)return "HDR · HLG";
        if(transfer==C.COLOR_TRANSFER_SDR)return "SDR";
        return "Chưa rõ HDR";
    }
    static String sound(String mime,int n){
        String type;
        switch(mime==null?"":mime){
            case "audio/ac3":type="Dolby Digital";break;
            case "audio/eac3":type="Dolby Digital Plus";break;
            case "audio/eac3-joc":type="Dolby Digital Plus / Atmos (JOC)";break;
            case "audio/true-hd":type="Dolby TrueHD";break;
            case "audio/vnd.dts":type="DTS";break;
            case "audio/vnd.dts.hd":type="DTS-HD";break;
            case "audio/mp4a-latm":type="AAC";break;
            default:type=mime==null?"Âm thanh":mime;
        }
        return type+(n>0?"  ·  "+n+" kênh":"");
    }
}
