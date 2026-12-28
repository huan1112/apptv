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
  ok(PublicDrive.input("Phim 4K "+f.page()+" ").id.equals(f.id));
  ok(PublicDrive.input(f.preview()).download().equals(f.download()));
  ok(PublicDrive.input("drive.google.com/file/u/0/d/"+f.id+"/view?usp=drivesdk").id.equals(f.id));
  ok(PublicDrive.input("https://drive.google.com/drive/u/0/open?id="+f.id).id.equals(f.id));
  ok(PublicDrive.input("https://drive.google.com.invalid/file/d/"+f.id)==null);
  ok(PublicDrive.input(f.page()+" "+f.page())==null);
  ok(f.confirmation(page.replace("https://drive.usercontent.google.com/download","/download").replace("AEz70l5_x:1700000000000","a+b/c=")).endsWith("&at=a%2Bb%2Fc%3D"));
  ok(f.confirmation(page.replace("drive.usercontent.google.com","drive.usercontent.google.com.invalid"))==null);
  ok(url!=null&&url.contains("&confirm=t")&&url.contains("&uuid=ab-12")&&url.endsWith("&at=AEz70l5_x%3A1700000000000"));
  ok(f.confirmation(page.replace("value=\"1234567890abcdef\"","value=\"otherfile0000000\""))==null);
  ok(PublicDrive.pageTitle(page).equals("Google Drive - Virus scan warning"));
  ok(PublicDrive.pageTitle("<html></html>").isEmpty());
  ok(PublicDrive.limit("Google Drive - Quota exceeded").contains("hết lượt tải"));
  ok(PublicDrive.limit("Google Drive - Virus scan warning")==null&&PublicDrive.limit("")==null);
  PublicDrive keyed=PublicDrive.shared(f.page()+"&resourcekey=key-12",f.id);
  ok(keyed!=null&&keyed.resourceHeader().equals(f.id+"/key-12"));
  ok(keyed.download().endsWith("&resourcekey=key-12"));
  ok(keyed.confirmation(page).contains("&resourcekey=key-12&confirm=t"));
  ok(PublicDrive.shared(keyed.page(),"otherfile0000000")==null);
  ok(PublicDrive.shared(null,f.id)==null);
  ok(PublicDrive.shared("https://drive.google.com/drive/folders/"+f.id,f.id)==null);
  ok(PublicDrive.shared("https://drive.google.com.fake.org/file/d/"+f.id,f.id)==null);
  ok(PublicDrive.shared(f.page()+"&resourcekey=a%0D%0Ab",f.id).resourceHeader().isEmpty());
  ok(PublicDrive.limit("Drive - QUOTA EXCEEDED")!=null);
  System.out.println("PASS Drive confirmation");
 }
}
