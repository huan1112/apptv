package vn.vela.tv;
import androidx.media3.common.C;
class SignalTest {
 public static void main(String[] args){
  assert Signal.refusal("downloadQuotaExceeded").contains("hết lượt tải");
  assert Signal.refusal("insufficientFilePermissions").contains("không cho phép");
  assert Signal.refusal("Forbidden")==null;
  assert !Signal.refusal("Quota exceeded for quota metric").contains("hết lượt tải");
  assert Signal.refusal("too many users have viewed").contains("hết lượt tải");
  assert Signal.sound("audio/vnd.dts",6).contains("5.1");
  assert Signal.picture("video/avc",null,C.COLOR_TRANSFER_SDR).equals("SDR");
  assert Signal.picture("video/hevc","dvhe.05.06",C.COLOR_TRANSFER_ST2084).equals("Dolby Vision");
  assert Signal.picture("video/hevc",null,C.COLOR_TRANSFER_ST2084).equals("HDR · PQ");
  assert Signal.picture("video/hevc",null,C.COLOR_TRANSFER_HLG).equals("HDR · HLG");
  assert Signal.picture(null,null,-1).equals("Chưa rõ HDR");
  assert Signal.sound("audio/mp4a-latm",2).contains("2 kênh");
  assert Signal.sound("audio/eac3-joc",6).contains("Atmos");
  assert Signal.sound("audio/eac3",6).contains("6 kênh");
  assert !Signal.sound("audio/eac3",6).contains("Atmos");
  System.out.println("PASS: source label tests");
 }
}
