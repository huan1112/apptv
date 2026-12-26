package vn.vela.tv;
class CloudRefTest{
 static void ok(boolean v){if(!v)throw new AssertionError();}
 public static void main(String[] args){
  String g=CloudRef.link(true,"1AbC_-9"),o=CloudRef.link(false,"ABC123!105");
  ok(CloudRef.parse(g).google&&CloudRef.parse(g).id.equals("1AbC_-9"));
  ok(!CloudRef.parse(o).google&&CloudRef.parse(o).id.equals("ABC123!105"));
  ok(CloudRef.link(true,"a/b")==null&&CloudRef.link(true,"a?token=x")==null&&CloudRef.link(true,"")==null);
  ok(CloudRef.parse(null)==null&&CloudRef.parse("https://drive.google.com/file/d/abc/view")==null);
  System.out.println("PASS account film address");
 }
}
