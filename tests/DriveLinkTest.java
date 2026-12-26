package vn.vela.tv;
class DriveLinkTest{
 static void ok(boolean v){if(!v)throw new AssertionError();}
 public static void main(String[] args){
  PublicDrive f=PublicDrive.parse("https://drive.google.com/file/d/1234567890abcdef/view");
  String page="<title>Google Drive - Virus scan warning</title><form id=\"download-form\" action=\"https://drive.usercontent.google.com/download\" method=\"get\">"
   +"<input type=\"hidden\" name=\"id\" value=\"1234567890abcdef\"><input type=\"hidden\" name=\"export\" value=\"download\">"
   +"<input type=\"hidden\" name=\"confirm\" value=\"t\"><input type=\"hidden\" name=\"uuid\" value=\"ab-12\">"
   +"<input type=\"hidden\" name=\"at\" value=\"AEz70l5_x:1700000000000\"></form>";
  String url=f.confirmation(page);
  ok(url!=null&&url.contains("&confirm=t")&&url.contains("&uuid=ab-12")&&url.endsWith("&at=AEz70l5_x%3A1700000000000"));
  ok(f.confirmation(page.replace("value=\"1234567890abcdef\"","value=\"otherfile0000000\""))==null);
  ok(PublicDrive.pageTitle(page).equals("Google Drive - Virus scan warning"));
  ok(PublicDrive.pageTitle("<html></html>").isEmpty());
  ok(PublicDrive.limit("Google Drive - Quota exceeded").contains("hết lượt tải"));
  ok(PublicDrive.limit("Google Drive - Virus scan warning")==null&&PublicDrive.limit("")==null);
  System.out.println("PASS Drive confirmation");
 }
}
