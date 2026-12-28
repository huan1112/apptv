package vn.vela.tv;
import java.util.*;
class BackupTest{
 static void ok(boolean v){if(!v)throw new AssertionError();}
 static boolean refused(String text){try{Backup.decode(text);return false;}catch(org.json.JSONException e){return true;}}
 public static void main(String[] args)throws Exception{
  Map<String,Map<String,?>> all=new LinkedHashMap<>();
  Map<String,Object> player=new LinkedHashMap<>();
  player.put("history","[[\"https://example.org/a\",\"Phim\",5,10,1]]");player.put("remember",true);player.put("n",7);player.put("t",9L);
  player.put("set",new HashSet<>(Arrays.asList("x","y")));
  all.put("player",player);all.put("pins",Collections.singletonMap("Kho","https://drive.google.com/drive/folders/abc"));
  all.put("errors",Collections.singletonMap("items","[]"));
  Map<String,Map<String,Object>> back=Backup.decode(Backup.encode(all));
  ok(back.get("player").equals(player));ok(back.get("pins").get("Kho").equals("https://drive.google.com/drive/folders/abc"));
  ok(!back.containsKey("errors"));
  ok(refused("x"));ok(refused("{}"));ok(refused("{\"vela\":2,\"data\":{}}"));ok(refused("{\"vela\":1,\"data\":{}}"));
  ok(refused("{\"vela\":1,\"data\":{\"pins\":{\"a\":[\"s\",\"file:///sdcard/x\"]}}}"));
  ok(refused("{\"vela\":1,\"data\":{\"player\":{\"a\":[\"q\",1]}}}"));
  System.out.println("PASS backup");
 }
}
