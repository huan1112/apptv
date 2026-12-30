use jni_sys::{JNIEnv, jstring, jclass, jint, jboolean};
use url::Url;

const ADS: &str = include_str!("../hosts.txt");
fn under(host: &str, root: &str) -> bool {
    host == root || host.strip_suffix(root).is_some_and(|s| s.ends_with('.'))
}
fn blocked(host: &str) -> bool {
    let host = host.trim_end_matches('.').to_ascii_lowercase();
    ADS.lines().map(str::trim).any(|d| !d.is_empty() && under(&host,d))
}
fn token(s: &str) -> bool {
    !s.is_empty() && s.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_' || b == b'-')
}
// Return a routing tag followed by an absolute HTTPS URL.
fn route(raw: &str) -> String {
    let s = raw.trim();
    if s.is_empty() || s.chars().any(char::is_control) || s.contains('\\') {return String::new()}
    let absolute = if s.contains("://") {s.to_owned()} else {
        if s.contains(' ') || !s.split('/').next().unwrap_or("").contains('.') {
            if s.contains(':') {return String::new()}
            let mut search=Url::parse("https://www.google.com/search").unwrap();
            search.query_pairs_mut().append_pair("q",s);
            return format!("W{search}")
        }
        format!("https://{s}")
    };
    let Ok(u)=Url::parse(&absolute) else {return String::new()};
    if u.scheme()!="https" || !u.username().is_empty() || u.password().is_some() || !u.has_host() {return String::new()}
    let host=u.host_str().unwrap_or("");
    let param=|key:&str| u.query_pairs().find(|(k,_)| k==key).map(|(_,v)|v.into_owned());
    if host=="drive.google.com" && u.port().is_none() {
        let id=match u.path() {
            "/open"|"/uc"=>param("id"),
            p=>p.strip_prefix("/file/d/").and_then(|p|p.split('/').next()).map(String::from)
        };
        if let Some(id)=id.filter(|s|token(s)) {
            let mut dl=Url::parse("https://drive.google.com/uc?export=download").unwrap();
            dl.query_pairs_mut().append_pair("id",&id);
            if let Some(key)=param("resourcekey").filter(|k|token(k)) {
                dl.query_pairs_mut().append_pair("resourcekey",&key);
            }
            return format!("C{dl}")
        }
    }
    if (host=="1drv.ms" || host=="onedrive.live.com" || under(host,"sharepoint.com")) &&
        u.port().is_none() && (u.path().len()>1 || u.query().is_some()) {
        let mut dl=u.clone();
        dl.set_fragment(None);
        if param("download").is_none() {dl.query_pairs_mut().append_pair("download","1");}
        return format!("C{dl}")
    }
    let ext=u.path().rsplit_once('.').map(|(_,e)|e.to_ascii_lowercase()).unwrap_or_default();
    let tag=match ext.as_str(){
        "mp4"|"mkv"|"avi"|"webm"|"m4v"|"mov"|"ts"|"m3u8"|"mpd"|"flv"|"mpeg"|"mpg"=>"V",
        _=>"W"
    };
    format!("{tag}{u}")
}
fn buffer(memory_mb:i32)->i32 {
    match memory_mb { ..=128=>12,129..=255=>24,_=>48 }
}
// Only invoked by the VM with a live JNIEnv and a Java String.
// GetStringRegion copies into Rust memory. No pinned JVM data survives this call.
unsafe fn input(env:*mut JNIEnv,s:jstring)->Option<String>{
    if s.is_null(){return None;}
    let api=&**env;
    let n=(api.GetStringLength?)(env,s);
    if !(0..=1048576).contains(&n){return None}
    let mut chars=vec![0u16;n as usize];
    (api.GetStringRegion?)(env,s,0,n,chars.as_mut_ptr());
    if (api.ExceptionCheck?)(env)!=0{return None}
    String::from_utf16(&chars).ok()
}
#[no_mangle]
pub unsafe extern "system" fn Java_vn_vela_tv_Core_route(env:*mut JNIEnv,_:jclass,s:jstring)->jstring{
    let Some(raw)=input(env,s) else{return std::ptr::null_mut()};
    let out: Vec<u16>=route(&raw).encode_utf16().collect();
    ((**env).NewString.unwrap())(env,out.as_ptr(),out.len() as jint)
}
#[no_mangle]
pub unsafe extern "system" fn Java_vn_vela_tv_Core_blocked(env:*mut JNIEnv,_:jclass,s:jstring)->jboolean{
    input(env,s).is_some_and(|v|blocked(&v)) as jboolean
}
#[no_mangle]
pub extern "system" fn Java_vn_vela_tv_Core_buffer(_:*mut JNIEnv,_:jclass,mb:jint)->jint{buffer(mb)}
#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn ads(){assert!(blocked("A.Doubleclick.NET."));assert!(!blocked("notdoubleclick.net"));}
    #[test] fn video(){assert_eq!(route("x.org/M.AVI?a=1"),"Vhttps://x.org/M.AVI?a=1");assert!(route("x.org/?q=.mp4").starts_with('W'));}
    #[test] fn drive(){assert_eq!(route("https://drive.google.com/file/d/ABC_1/view?resourcekey=x-y"),"Chttps://drive.google.com/uc?export=download&id=ABC_1&resourcekey=x-y");}
    #[test] fn microsoft(){assert_eq!(route("https://1drv.ms/v/s!x?e=ab"),"Chttps://1drv.ms/v/s!x?e=ab&download=1");}
    #[test] fn spoof(){assert!(route("drive.google.com.evil.org/file/d/a/view").starts_with('W'));assert!(route("evilsharepoint.com/a").starts_with('W'));}
    #[test] fn reject(){for s in ["javascript:alert(1)","file:///tmp/a","http://x.com","https://user:pwd@x.org",""] {assert_eq!(route(s),"");}}
    #[test] fn query(){assert!(route("phim mới").starts_with("Whttps://www.google.com/search?q="));}
    #[test] fn limits(){assert_eq!([96,192,512].map(buffer),[12,24,48]);}
}

pub mod tv;
unsafe fn java_text(env:*mut JNIEnv, text:String)->jstring {
    let raw:Vec<u16>=text.encode_utf16().collect();
    ((**env).NewString.unwrap())(env,raw.as_ptr(),raw.len() as jint)
}
#[no_mangle]
pub unsafe extern "system" fn Java_vn_vela_tv_Core_playlist(env:*mut JNIEnv,_:jclass,s:jstring,base:jstring)->jstring{
    let result=input(env,s).zip(input(env,base)).map(|(raw,url)|tv::playlist(&raw,&url)).unwrap_or_default();
    java_text(env,result)
}
#[no_mangle]
pub unsafe extern "system" fn Java_vn_vela_tv_Core_sources(env:*mut JNIEnv,_:jclass,s:jstring,preferred:jint)->jstring{
    let mut list=tv::sources(&input(env,s).unwrap_or_default());
    if !list.is_empty(){let index=preferred.rem_euclid(list.len() as i32);list.rotate_left(index as usize);}
    java_text(env,list.join("\n"))
}
#[no_mangle]
pub extern "system" fn Java_vn_vela_tv_Core_window(_:*mut JNIEnv,_:jclass,net:i64,rate:i64,stable:jboolean)->jint{
    tv::window(net,rate,stable!=0)
}

pub mod drive;
unsafe fn bytes(env:*mut JNIEnv,a:jni_sys::jbyteArray)->Vec<u8>{
    if a.is_null(){return Vec::new()}
    let api=&**env;
    let n=(api.GetArrayLength.unwrap())(env,a);
    if !(1..=12*1024*1024).contains(&n){return Vec::new()}
    let mut data=vec![0u8;n as usize];
    (api.GetByteArrayRegion.unwrap())(env,a,0,n,data.as_mut_ptr().cast());
    if (api.ExceptionCheck.unwrap())(env)!=0{return Vec::new()}
    data
}
#[no_mangle]
pub unsafe extern "system" fn Java_vn_vela_tv_Core_folder(env:*mut JNIEnv,_:jclass,first:jni_sys::jbyteArray,embed:jni_sys::jbyteArray,sorted:jni_sys::jbyteArray)->jstring{
    java_text(env,drive::folder(&bytes(env,first),&bytes(env,embed),&bytes(env,sorted)))
}
#[no_mangle]
pub unsafe extern "system" fn Java_vn_vela_tv_Core_manifest(env:*mut JNIEnv,_:jclass,s:jstring)->jboolean{
    input(env,s).is_some_and(|v|tv::manifest(&v)) as jboolean
}
#[no_mangle]
pub unsafe extern "system" fn Java_vn_vela_tv_Core_free(env:*mut JNIEnv,_:jclass,s:jstring,group:jstring,only:jstring,home:jboolean)->jstring{
    let text=|v|input(env,v).unwrap_or_default();
    java_text(env,tv::free(&text(s),&text(group),&text(only),home!=0))
}

mod smart;
#[no_mangle]
pub unsafe extern "system" fn Java_vn_vela_tv_Core_catalog(env:*mut JNIEnv,_:jclass,s:jstring)->jstring{
    java_text(env,smart::catalog(&input(env,s).unwrap_or_default()))
}
#[no_mangle]
pub extern "system" fn Java_vn_vela_tv_Core_stride(_:*mut JNIEnv,_:jclass,held:i64)->jint{
    smart::stride(held)
}
#[no_mangle]
pub extern "system" fn Java_vn_vela_tv_Core_score(_:*mut JNIEnv,_:jclass,ms:i64,height:jint,errors:jint)->jint{
    smart::score(ms,height,errors)
}

mod tvhay;
#[no_mangle]
pub unsafe extern "system" fn Java_vn_vela_tv_Core_episode(env:*mut JNIEnv,_:jclass,json:jstring,slug:jstring,part:jstring,lang:jint,year:jint)->jstring{
    let result=input(env,json).zip(input(env,slug)).zip(input(env,part))
        .and_then(|((data,id),ep)|tvhay::episode(&data,&id,&ep,lang,year)).unwrap_or_default();
    java_text(env,result)
}
#[no_mangle]
pub unsafe extern "system" fn Java_vn_vela_tv_Core_episodeExcept(env:*mut JNIEnv,_:jclass,json:jstring,slug:jstring,part:jstring,lang:jint,year:jint,failed:jstring)->jstring{
    let result=input(env,json).zip(input(env,slug)).zip(input(env,part)).zip(input(env,failed))
        .and_then(|(((data,id),ep),skip)|tvhay::episode_except(&data,&id,&ep,lang,year,&skip)).unwrap_or_default();
    java_text(env,result)
}
#[no_mangle]
pub unsafe extern "system" fn Java_vn_vela_tv_Core_hayFrame(env:*mut JNIEnv,_:jclass,s:jstring)->jstring{
    java_text(env,input(env,s).and_then(|src|tvhay::frame(&src)).unwrap_or_default())
}
#[no_mangle]
pub unsafe extern "system" fn Java_vn_vela_tv_Core_shelf(env:*mut JNIEnv,_:jclass,s:jstring)->jstring{
    java_text(env,tvhay::shelf(&input(env,s).unwrap_or_default()))
}
#[no_mangle]
pub extern "system" fn Java_vn_vela_tv_Core_ahead(_:*mut JNIEnv,_:jclass,base:jint,net:i64,rate:i64,seek:jboolean,mb:jint)->jint{
    smart::ahead(base,net,rate,seek!=0,mb)
}
