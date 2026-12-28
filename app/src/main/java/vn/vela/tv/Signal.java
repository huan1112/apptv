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
    static String refusal(String response){
        String s=response.toLowerCase(java.util.Locale.ROOT);
        if(s.contains("downloadquotaexceeded")||s.contains("too many users have viewed")||
           s.contains("quá nhiều người dùng đã xem")||s.contains("quá nhiều người đã xem"))
            return "Drive báo tệp tạm hết lượt tải. Hãy thử lại sau.";
        if(s.contains("cannotdownloadfile")||s.contains("filenotdownloadable")||s.contains("insufficientfilepermissions"))
            return "Drive không cho phép tải bản gốc bằng tài khoản này.";
        if(s.contains("ratelimitexceeded"))return "Drive giới hạn tốc độ yêu cầu. Hãy chờ rồi thử lại.";
        if(s.contains("quota exceeded")||s.contains("quotaexceeded"))return "Drive báo chạm hạn mức nhưng chưa xác định loại hạn mức.";
        return null;
    }
    static String sound(String mime,int n){
        String type;
        switch(mime==null?"":mime){
            case "audio/ac3":type="Dolby Digital";break;
            case "audio/eac3":type="Dolby Digital Plus";break;
            case "audio/eac3-joc":type="Dolby Digital Plus / Atmos (JOC)";break;
            case "audio/true-hd":type="Dolby TrueHD";break;
            case "audio/vnd.dts":type="DTS";break;
            case "audio/vnd.dts.uhd":case "audio/vnd.dts.uhd;profile=p2":type="DTS:X";break;
            case "audio/vnd.dts.hd":type="DTS-HD";break;
            case "audio/mp4a-latm":type="AAC";break;
            default:type=mime==null?"Âm thanh":mime;
        }
        return type+(n>0?"  ·  "+n+" kênh"+(n==6?" (thường là 5.1)":n==8?" (thường là 7.1)":""):"");
    }
}
