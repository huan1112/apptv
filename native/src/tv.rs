use std::collections::HashSet;
use url::Url;

pub fn window(net:i64,rate:i64,stable:bool)->i32{
    if stable {30} else if net<=0||rate<=0 {16}
    else if (net as i128)*10<(rate as i128)*14 {30}
    else if (net as i128)*10<(rate as i128)*25 {18} else {12}
}

pub fn sources(id:&str)->Vec<String>{
    const F:&str="https://live.fptplay53.net";
    let mut a=Vec::new();
    match id {
        "vtv1"|"vtv2"|"vtv3"|"vtv4"|"vtv5"|"vtv7"|"vtv8"|"vtv9"|"vtvct" =>
            a.push(format!("https://vtvgolive-failover.vtvdigital.vn/vtvgo/{id}-manifest.m3u8")),
        "htv2"|"htv7"|"htv9"|"thvl1"|"thvl2"=>a.push(format!("https://e2.endpoint.cdn.sctvonline.vn/hls/{id}/index.m3u8")),
        "htv3"=>a.push(format!("{F}/epzhd1/htv3_hls.smil/chunklist.m3u8")),
        "htvthethao"=>a.push(format!("{F}/live/media/htvthethao/live247-hls-avc/index.m3u8")),
        "vtv5-tay-nam-bo"|"vtv5-tay-nguyen"=>{
            let (server,k)=if id.ends_with("nam-bo"){("live-a.fptplay53.net","vtv5tnb")}else{("vips-livecdn.fptplay.net","vtv5tn")};
            a.push(format!("{F}/live/media/{k}/live-hls-avc/index.m3u8"));
            a.push(format!("https://{server}/live/media/{k}/live-hls-avc/index.m3u8"));
        }
        _=>return a
    }
    match id{
        "htv7"|"vtv1"|"vtv2"|"vtv3"|"vtv4"|"vtv9"=>a.push(format!("{F}/live/media/{id}/live247-hls-avc/index.m3u8")),
        "htv2"|"htv9"|"vtv8"=>a.push(format!("{F}/epzhd1/{id}hd_vhls.smil/chunklist.m3u8")),
        "vtv5"=>a.push("https://live-a.fptplay53.net/live/media/VTV5HD/live_hls_avc/index.m3u8".into()),
        _=>()
    }
    if matches!(id,"vtv3"|"vtv7"|"vtv9"){a.push(format!("https://e2.endpoint.cdn.sctvonline.vn/hls/{id}/index.m3u8"));}
    a
}
fn valid(u:&Url)->bool{
    u.scheme()=="https"&&u.has_host()&&u.username().is_empty()&&u.password().is_none()&&u.as_str().len()<=4096
}
pub const LIMIT:usize=400;
/// A stream address requested by a broadcaster's own page. Ads are skipped.
pub fn manifest(raw:&str)->bool{
    Url::parse(raw).is_ok_and(|u|valid(&u)&&u.path().to_ascii_lowercase().ends_with(".m3u8")&&!crate::blocked(u.host_str().unwrap_or("")))
}
/// Re-streaming relays and private boxes. Only stations' own servers are kept.
fn relay(u:&Url)->bool{
    let h=u.host_str().unwrap_or("").to_ascii_lowercase();
    u.port().is_some()||matches!(u.host(),Some(url::Host::Ipv4(_)|url::Host::Ipv6(_)))||h.contains("drm")
        ||[".xyz",".pw",".top","duckdns.org","dynu.net","dpdns.org","ddns.net","workers.dev","github.io","githubusercontent.com","onrender.com","pishow.tv","tangotv.in","smartplaytv.in","ektv.in","antik.sk","aynaott.com"].iter().any(|s|h.ends_with(s))
}
/// Free channels from a public list: "title\tid\turl url…\tgroup". `only` limits names, separated by '|'.
pub fn free(raw:&str,group:&str,only:&str,home:bool)->String{
    let mut rows:Vec<(String,String,Vec<String>)>=Vec::new();
    let (mut name,mut id)=("",String::new());
    for line in raw.lines().map(str::trim){
        if line.starts_with("#EXTINF:"){
            name=line.rsplit_once(',').map_or("",|(_,v)|v.trim());
            id=line.split_once("tvg-id=\"").and_then(|(_,v)|v.split_once('"')).map_or("",|(i,_)|i).to_owned();
            // "@HD" is another quality of the same channel, "@English" is another programme.
            if let Some((c,feed))=id.split_once('@'){if matches!(feed,"SD"|"HD"|"FHD"|"UHD"|""){id=c.to_owned()}}
        }else if !line.is_empty()&&!line.starts_with('#'){
            let (n,key)=(std::mem::take(&mut name),std::mem::take(&mut id));
            let Ok(u)=Url::parse(line) else{continue};
            if n.is_empty()||!valid(&u)||relay(&u)||!home&&n.contains("[Geo-blocked]"){continue}
            let title=field(n.split(['(','[']).next().unwrap_or("").trim());
            let low=title.to_lowercase();
            if title.is_empty()||!only.is_empty()&&!only.split('|').any(|w|low.starts_with(w)){continue}
            let key=if key.is_empty(){title.clone()}else{field(&key)};
            let url=u.to_string();
            match rows.iter_mut().find(|r|r.1==key){
                Some(r)=>if r.2.len()<8&&!r.2.contains(&url){r.2.push(url)},
                None=>if rows.len()<LIMIT{rows.push((title,key,vec![url]))}
            }
        }
    }
    rows.iter().map(|(t,k,u)|format!("{t}\t{k}\t{}\t{}",u.join(" "),field(group))).collect::<Vec<_>>().join("\n")
}
fn field(s:&str)->String{s.chars().filter(|c|!c.is_control()).take(90).collect()}
// Only create playback entries. Never fetch URLs while parsing an imported playlist.
pub fn playlist(raw:&str,base:&str)->String{
    let Ok(root)=Url::parse(base) else{return String::new()};
    if !valid(&root)||raw.len()>1048576{return String::new()}
    let raw=raw.trim_start_matches('\u{feff}').trim();
    if raw.starts_with("#EXTM3U")&&raw.lines().any(|l|l.starts_with("#EXT-X-STREAM-INF:")||l.starts_with("#EXT-X-TARGETDURATION:")){
        return format!("{}\tHLS\t{}",root.host_str().unwrap_or("HLS"),root)
    }
    let mut entries=Vec::new();let mut seen=HashSet::new();
    let (mut name,mut id)=("","");
    for line in raw.lines().map(str::trim){
        if line.is_empty(){continue}
        if line.starts_with("#EXTINF:"){
            name=line.split_once(',').map(|(_,v)|v.trim()).unwrap_or("");
            id=line.split_once("tvg-id=\"").and_then(|(_,v)|v.split_once('"')).map(|(i,_)|i).unwrap_or(name);
        }else if !line.starts_with('#'){
            if !line.starts_with('<')&&line.len()<=4096&&(line.starts_with("https://")||raw.starts_with("#EXTM3U")){
                if let Ok(u)=root.join(line){
                    if valid(&u)&&seen.insert(u.to_string()){
                        let title=if name.is_empty(){format!("IPTV {}",entries.len()+1)}else{field(name)};
                        entries.push(format!("{title}\t{}\t{u}",field(id)));
                        if entries.len()>=LIMIT {break}
                    }
                }
            }
            name="";id="";
        }
    }
    entries.join("\n")
}
#[cfg(test)]
mod tests{
    use super::*;
    #[test]fn vod(){assert_eq!(window(50,20,false),12);assert_eq!(window(27,20,false),30);assert_eq!(window(500,20,true),30);assert_eq!(window(0,20,false),16);}
    #[test]fn parse(){
        let x=playlist("#EXTM3U\n#EXTINF:-1 tvg-id=\"abc\",Tin tức\n../tv.m3u8\n../tv.m3u8\nfile:///foo\nhttps://abc:p@example.org/\nhttp://example.org/","https://a.vn/a/test");
        assert_eq!(x,"Tin tức\tabc\thttps://a.vn/tv.m3u8");
        assert!(playlist("<html>","https://a.vn/").is_empty());
        assert_eq!(playlist("#EXTM3U\n#EXT-X-STREAM-INF:1\nlow\nhigh","https://a.vn/master").lines().count(),1);
    }
    #[test]fn free_list(){
        let raw="#EXTM3U\n#EXTINF:-1 tvg-id=\"A.vn@SD\",Đài A (720p) [Geo-blocked]\nhttps://a.vn/1.m3u8\n#EXTINF:-1 tvg-id=\"A.vn@HD\",Đài A HD\nhttps://a.vn/2.m3u8\n#EXTINF:-1 tvg-id=\"VTV1.vn@SD\",VTV1\nhttps://a.vn/3.m3u8\n#EXTINF:-1,B\nhttps://x.duckdns.org/b.m3u8\n#EXTINF:-1,C\nhttps://c.vn:8443/c.m3u8\n#EXTINF:-1,D\nhttp://d.vn/d.m3u8";
        assert_eq!(free(raw,"Tỉnh","",true),"Đài A\tA.vn\thttps://a.vn/1.m3u8 https://a.vn/2.m3u8\tTỉnh\nVTV1\tVTV1.vn\thttps://a.vn/3.m3u8\tTỉnh");
        assert_eq!(free(raw,"Tỉnh","đài",false),"Đài A HD\tA.vn\thttps://a.vn/2.m3u8\tTỉnh");
        assert_eq!(free(raw,"Tỉnh","dw|cna",true),"");
    }
    #[test]fn origin(){
        assert!(manifest("https://cdn.vtv.vn/a/Index.M3U8?token=x"));
        for s in ["http://a.vn/x.m3u8","https://a.vn/x.ts","https://a.vn/?u=x.m3u8","https://x.doubleclick.net/a.m3u8"]{assert!(!manifest(s));}
    }
    #[test]fn limit(){let p=(0..LIMIT+50).map(|i|format!("https://x.vn/{i}\n")).collect::<String>();assert_eq!(playlist(&p,"https://x.vn/").lines().count(),LIMIT);}
    #[test]fn stations(){
        let mut all=HashSet::new();let mut multi=0;
        for id in "vtv1 vtv2 vtv3 vtv4 vtv5 vtv7 vtv8 vtv9 htv2 htv3 htv7 htv9 thvl1 thvl2 vtvct vtv5-tay-nam-bo vtv5-tay-nguyen htvthethao".split_whitespace(){
            let a=sources(id);assert!(!a.is_empty());if a.len()>1{multi+=1;}
            for s in a {assert!(valid(&Url::parse(&s).unwrap())&&all.insert(s));}
        }
        assert_eq!((all.len(),multi),(33,13));assert!(sources("unknown").is_empty());
    }
}
