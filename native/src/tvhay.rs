// Resolve an exact movie and edition from the public PhimAPI response.
// Never treat a player page, subtitles or a similarly named film as a stream.
use url::Url;
use serde_json::Value;

fn part_key(s:&str)->String {
    let s=s.trim().to_lowercase();
    let n=s.strip_prefix("tap-").or_else(||s.strip_prefix("tap ")).or_else(||s.strip_prefix("tập ")).unwrap_or(&s);
    if !n.is_empty()&&n.bytes().all(|x|x.is_ascii_digit()){
        return n.parse::<u32>().map(|k|k.to_string()).unwrap_or(s);
    }
    s
}
fn allowed(raw:&str)->bool{
    if !crate::tv::manifest(raw){return false}
    let Ok(u)=Url::parse(raw) else{return false};
    let host=u.host_str().unwrap_or("");
    u.port().is_none()&&u.fragment().is_none()&&
    // Dated CDN domains are separate registrations, not a wildcard for any number.
    (host=="v7.kkphimplayer261206.com"||host=="a.kvp1226.com"||crate::under(host,"cdn-player.com")||crate::under(host,"phimapi.com")||
     (1..=20).any(|n|crate::under(host,&format!("kkphimplayer{n}.com"))))
}
pub fn episode(data:&str,id:&str,part:&str,lang:i32,year:i32)->Option<String>{
    episode_except(data,id,part,lang,year,"")
}
pub fn episode_except(data:&str,id:&str,part:&str,lang:i32,year:i32,failed:&str)->Option<String>{
    let v:Value=serde_json::from_str(data).ok()?;
    let movie=&v["movie"];
    if id.is_empty()||part.is_empty()||movie["slug"].as_str()?!=id{return None}
    if year>0&&movie["year"].to_string().trim_matches('"')!=year.to_string(){return None}
    let key=part_key(part);
    for group in v["episodes"].as_array()? {
        let name=group["server_name"].as_str().unwrap_or("").to_lowercase();
        if !match lang{1=>name.contains("thuyết minh")||name.contains("thuyet minh"),
            2=>name.contains("lồng tiếng")||name.contains("long tieng"),_=>false}{continue}
        let Some(rows)=group["server_data"].as_array() else{continue};
        for row in rows {
            let ep=row["slug"].as_str().filter(|v|!v.is_empty()).or_else(||row["name"].as_str()).unwrap_or("");
            if part_key(ep)!=key{continue}
            if let Some(url)=row["link_m3u8"].as_str().filter(|s|*s!=failed&&allowed(s)){return Some(url.to_owned())}
        }
    }
    None
}
#[cfg(test)]
mod tests{
    use super::*;
    const DATA:&str=r#"{"movie":{"slug":"fixture","year":2025},"episodes":[{"server_name":"Vietsub","server_data":[{"slug":"tap-1","link_m3u8":"https://s6.cdn-player.com/sub.m3u8"}]},{"server_name":"Thuyết Minh #1","server_data":[{"slug":"tap-01","link_m3u8":"https://s6.cdn-player.com/one.m3u8?t=123"}]}]}"#;
    #[test]fn language(){
        assert_eq!(episode(DATA,"fixture","tap-1",1,2025).as_deref(),Some("https://s6.cdn-player.com/one.m3u8?t=123"));
        assert!(episode(DATA,"fixture","tap-1",2,2025).is_none());
    }
    #[test]fn other_server_same_episode(){
        let more=DATA.replace(r#""slug":"tap-01""#,r#""slug":"tap-1","link_m3u8":"https://s6.cdn-player.com/bad.m3u8"},{"slug":"tap-01""#);
        assert_eq!(episode_except(&more,"fixture","tap-1",1,2025,"https://s6.cdn-player.com/bad.m3u8").as_deref(),
            Some("https://s6.cdn-player.com/one.m3u8?t=123"));
        assert!(episode_except(DATA,"fixture","tap-1",1,2025,"https://s6.cdn-player.com/one.m3u8?t=123").is_none());
    }
    #[test]fn exact(){
        for (id,ep,year) in [("other","tap-1",2025),("fixture","tap-10",2025),("fixture","full",2025),("fixture","tap-1",1999)]{
            assert!(episode(DATA,id,ep,1,year).is_none());
        }
    }
    #[test]fn dubbed_full_on_dated_cdn(){
        let host="v7.kkphimplayer261206.com";
        let media=format!("https://{host}/20260913/fixture/index.m3u8");
        let player=format!("https://player.phimapi.com/player/?url={media}");
        assert_eq!(frame(&player).as_deref(),Some(media.as_str()));
        let film=serde_json::json!({"movie":{"slug":"sieu-canh-khuyen","year":2025},
            "episodes":[{"server_name":"Lồng Tiếng","server_data":[{"slug":"full","link_m3u8":media}]}]});
        let data=film.to_string();
        assert_eq!(episode(&data,"sieu-canh-khuyen","full",2,2025).as_deref(),Some(media.as_str()));
        assert!(episode(&data,"sieu-canh-khuyen","full",1,2025).is_none());
        for other in ["v7.kkphimplayer261206.com.invalid","v7.kkphimplayer000000.com","v7.kkphimplayer261206.com:1234","user@v7.kkphimplayer261206.com"]{
            assert!(frame(&player.replace(host,other)).is_none());
        }
        assert!(frame(&player.replace("index.m3u8","index.html")).is_none());
    }
    #[test]fn restrict(){
        for u in ["http://s6.cdn-player.com/f.m3u8","https://cdn-player.com.example.org/f.m3u8","https://127.0.0.1/f.m3u8","https://a@cdn-player.com/f.m3u8","https://s6.cdn-player.com/player/"]{
            assert!(!allowed(u));
        }
    }
}

pub fn frame(raw:&str)->Option<String>{
    let u=Url::parse(raw).ok()?;
    let origin=u.origin().ascii_serialization();
    let player=matches!((origin.as_str(),u.path()),
        ("https://player.phimapi.com","/player/"|"/player")|("https://tvhay.buzz","/player.php"));
    if !player||!u.username().is_empty()||u.password().is_some()||u.fragment().is_some(){return None}
    let mut targets=u.query_pairs().filter(|(k,_)|k=="url");
    let target=targets.next()?.1.into_owned();
    if targets.next().is_some(){return None}
    allowed(&target).then_some(target)
}
#[cfg(test)]
#[test]
fn public_frame(){
    let src="https://player.phimapi.com/player/?url=https://a.kvp1226.com/20261110/sample/index.m3u8";
    let alternate="https://tvhay.buzz/player.php?url=https%3A%2F%2Fv7.kkphimplayer261206.com%2Fsample%2Findex.m3u8&title=Film";
    assert_eq!(frame(alternate).as_deref(),Some("https://v7.kkphimplayer261206.com/sample/index.m3u8"));
    for bad in ["tvhay.buzz.evil","tvhay.buzz:8443","evil@tvhay.buzz"]{
        assert!(frame(&alternate.replace("tvhay.buzz",bad)).is_none());
    }
    assert!(frame(&format!("{alternate}&url=foo")).is_none());
    assert!(frame(&alternate.replace("/player.php","/redirect.php")).is_none());
    assert!(frame(&src.replace("/player/?","/player?")).is_some());
    assert_eq!(frame(src).as_deref(),Some("https://a.kvp1226.com/20261110/sample/index.m3u8"));
    assert!(frame(&src.replace("player.phimapi.com","player.phimapi.com.invalid")).is_none());
    assert!(frame(&src.replace("a.kvp1226.com","127.0.0.1")).is_none());
    assert!(frame("https://player.phimapi.com/player/?url=https%3A%2F%2Fs6.cdn-player.com%2Fa.m3u8%3Fx%3D1").is_some());
}

// One batch per shelf. Keep site order, refresh metadata on repeat visits,
// retain older cards when only the leading page has changed.
pub fn shelf(raw:&str)->String {
    let Ok(Value::Array(items))=serde_json::from_str(raw) else{return "[]".into()};
    let mut seen=std::collections::HashSet::new();
    let rows:Vec<_>=items.iter().filter(|v|{
        let Some(id)=v[0].as_str() else{return false};
        !id.is_empty() && id.len()<=180 && id.bytes().all(|b|b.is_ascii_lowercase()||b.is_ascii_digit()||b==b'-'||b==b'_')
            && v[1].as_str().is_some_and(|s|!s.trim().is_empty())
            && seen.insert(id.to_owned())
    }).take(12).collect();
    serde_json::to_string(&rows).unwrap_or_else(|_|"[]".into())
}
#[cfg(test)]
#[test]
fn updates(){
    assert_eq!(shelf(r#"[["b","Mới"],["a","Tập 8"],["a","Tập 7"],["../","X"]]"#),r#"[["b","Mới"],["a","Tập 8"]]"#);
    assert_eq!(shelf("invalid"),"[]");
}
