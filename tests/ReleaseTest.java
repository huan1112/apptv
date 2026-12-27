package vn.vela.tv;
import org.json.*;
class ReleaseTest {
 public static void main(String[] args)throws Exception{
    String repo=Release.DEFAULT;
    assert Release.rank("1.7.25")>Release.rank("1.6.24");
    assert repo.equals("huan1112/apptv");
    assert repo.equals(Release.repo("https://github.com/huan1112/apptv.git"));
    assert repo.equals(Release.repo("huan1112/apptv"));
    assert Release.repo("https://github.com.fake.org/huan1112/apptv")==null;
    assert Release.repo("demo/..")==null;
    assert Release.rank("0.11")>Release.rank("0.9.1");
    assert Release.rank("0.11.1")>Release.rank("0.11");
    JSONObject j=new JSONObject().put("tag_name","v0.12");
    JSONArray files=new JSONArray();j.put("assets",files);
    for(String kind:new String[]{"","-ARM32","-ARM64"}){
        String name="VelaTV-0.12"+kind+".apk";
        files.put(new JSONObject().put("name",name).put("size",27368624)
         .put("browser_download_url","https://github.com/huan1112/apptv/releases/download/v0.12/"+name)
         .put("digest","sha256:"+"a".repeat(64)));
    }
    assert Release.from(repo,j.toString(),"arm64-v8a").url.endsWith("-ARM64.apk");
    assert Release.from(repo,j.toString(),"armeabi-v7a").url.endsWith("-ARM32.apk");
    assert Release.from(repo,j.toString(),"x86_64").url.endsWith("0.12.apk");
    for(String field:new String[]{"digest","browser_download_url","size"}){
        JSONObject bad=new JSONObject(j.toString());
        bad.getJSONArray("assets").getJSONObject(0).put(field,field.equals("size")?-1:"https://example.invalid/not-an-apk");
        try{Release.from(repo,bad.toString(),"x86_64");throw new AssertionError(field);}catch(IllegalArgumentException ok){}
    }
    System.out.println("PASS GitHub repository, version, CPU fallback, digest/URL/size rejection");
 }
}
