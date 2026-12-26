//! Public Drive folder listings. Works on the raw response bytes, no regex and no DOM.
use std::cmp::Ordering;
use std::collections::{HashMap, HashSet};
use serde_json::Value;
use url::Url;

const FOLDER:&str="application/vnd.google-apps.folder";
const SHORTCUT:&str="application/vnd.google-apps.shortcut";
const MEDIA:&[&str]=&["mp4","mkv","avi","webm","m4v","mov","ts","wmv","mpg","mpeg","flv","3gp","m2ts","mts","vob","ogv","rmvb","divx","asf","f4v"];

#[derive(Debug,Clone,PartialEq)]
pub struct Item{pub id:String,pub key:String,pub title:String,pub folder:bool}

fn is_id(s:&str)->bool{(10..=160).contains(&s.len())&&crate::token(s)}
fn media(name:&str)->bool{
    name.rsplit_once('.').is_some_and(|(n,e)|!n.is_empty()&&MEDIA.iter().any(|m|e.eq_ignore_ascii_case(m)))
}
fn between<'a>(s:&'a str,open:&str,close:&str)->Option<&'a str>{
    let rest=&s[s.find(open)?+open.len()..];
    Some(&rest[..rest.find(close)?])
}
fn unescape(s:&str)->String{
    let mut out=String::with_capacity(s.len());let mut rest=s;
    while let Some(at)=rest.find('&'){
        out.push_str(&rest[..at]);rest=&rest[at..];
        let hit=rest.find(';').filter(|&e|e<=9).and_then(|e|{
            let c=match &rest[1..e]{
                "amp"=>'&',"lt"=>'<',"gt"=>'>',"quot"=>'"',"apos"=>'\'',"nbsp"=>' ',
                k=>{
                    let n=k.strip_prefix('#')?;
                    let v=match n.strip_prefix(['x','X']){Some(h)=>u32::from_str_radix(h,16),None=>n.parse()}.ok()?;
                    char::from_u32(v)?
                }
            };
            Some((c,e+1))
        });
        match hit{Some((c,n))=>{out.push(c);rest=&rest[n..];}None=>{out.push('&');rest=&rest[1..];}}
    }
    out.push_str(rest);out
}
fn clean(s:&str)->String{s.chars().map(|c|if c.is_control(){' '}else{c}).collect::<String>().trim().to_owned()}
/// (id, resource key, is folder)
fn link(raw:&str)->Option<(String,String,bool)>{
    let u=Url::parse(raw).ok()?;
    if u.scheme()!="https"||u.host_str()!=Some("drive.google.com"){return None}
    let param=|k:&str|u.query_pairs().find(|(n,_)|n==k).map(|(_,v)|v.into_owned());
    let seg:Vec<&str>=u.path_segments()?.filter(|s|!s.is_empty()).collect();
    let (id,folder)=if let Some(i)=seg.iter().position(|s|*s=="folders"){(seg[i+1..].last()?.to_string(),true)}
        else if seg.first()==Some(&"file"){(seg.get(seg.iter().position(|s|*s=="d")?+1)?.to_string(),false)}
        else {(param("id")?,false)};
    if !is_id(&id){return None}
    Some((id,param("resourcekey").filter(|k|crate::token(k)).unwrap_or_default(),folder))
}
/// Rows the folder page carries before Google cuts the list.
const BATCH:usize=50;
/// Embedded list. It holds every row but silently leaves out files whose owner
/// turned downloads off, so it only completes a cut folder page.
/// The second value holds shortcuts, which this view does not resolve.
pub fn embedded(html:&str)->Option<(Vec<Item>,Vec<String>)>{
    if !html.contains("flip-"){return None}
    let (mut list,mut links)=(Vec::new(),Vec::new());
    for row in html.split("class=\"flip-entry\"").skip(1){
        let Some((id,key,folder))=between(row,"href=\"","\"").and_then(|h|link(&unescape(h))) else{continue};
        let Some(title)=row.find("class=\"flip-entry-title\"").and_then(|i|between(&row[i..],">","<")) else{continue};
        let title=clean(&unescape(title));
        let kind=between(row,"/type/","\"").unwrap_or("");
        if kind.contains("shortcut"){links.push(id);continue}
        if folder||kind.starts_with("video/")||media(&title){list.push(Item{id,key,title,folder});}
    }
    Some((list,links))
}
pub struct Page{list:Vec<Item>,links:HashSet<String>,ids:HashSet<String>}
/// Rows of the normal folder page, shortcuts resolved.
pub fn page(html:&str)->Option<Page>{
    let at=html.find("_DRIVE_ivd']").or_else(||html.find("_DRIVE_ivd\"]"))?+12;
    let rest=&html[at..];let rest=&rest[rest.find('\'')?+1..];
    let mut data=String::new();let mut it=rest.chars();
    loop{
        match it.next()?{
            '\''=>break,
            '\\'=>match it.next()?{
                'x'=>{let h=[it.next()?,it.next()?].iter().collect::<String>();data.push(char::from(u8::from_str_radix(&h,16).ok()?));}
                c@('\''|'\\')=>data.push(c),
                c=>{data.push('\\');data.push(c);}
            },
            c=>data.push(c)
        }
    }
    let root:Value=serde_json::from_str(&data).ok()?;
    let (mut list,mut links,mut ids)=(Vec::new(),HashSet::new(),HashSet::new());
    let text=|v:&Value,i:usize|v.get(i).and_then(Value::as_str).unwrap_or("").to_owned();
    for row in root.get(0).and_then(Value::as_array).into_iter().flatten(){
        let (mut id,title,mut kind)=(text(row,0),clean(&text(row,2)),text(row,3));
        ids.insert(id.clone());
        if kind==SHORTCUT{
            links.insert(id);
            let Some(t)=row.get(131) else{continue};
            id=text(t,0);kind=text(t,2);
        }
        let folder=kind==FOLDER;
        if is_id(&id)&&(folder||kind.starts_with("video/")||media(&title)){list.push(Item{id,key:String::new(),title,folder});}
    }
    Some(Page{list,links,ids})
}
/// "Tập 2" sorts before "Tập 10".
fn natural(a:&str,b:&str)->Ordering{
    let (mut a,mut b)=(a.chars().peekable(),b.chars().peekable());
    let number=|it:&mut std::iter::Peekable<std::str::Chars>|{
        let mut s=String::new();
        while let Some(c)=it.next_if(char::is_ascii_digit){if !(s.is_empty()&&c=='0'){s.push(c);}}
        s
    };
    loop{
        match (a.peek().copied(),b.peek().copied()){
            (None,None)=>return Ordering::Equal,(None,_)=>return Ordering::Less,(_,None)=>return Ordering::Greater,
            (Some(x),Some(y))=>{
                let o=if x.is_ascii_digit()&&y.is_ascii_digit(){
                    let (m,n)=(number(&mut a),number(&mut b));m.len().cmp(&n.len()).then(m.cmp(&n))
                }else{a.next();b.next();x.to_lowercase().cmp(y.to_lowercase())};
                if o!=Ordering::Equal{return o}
            }
        }
    }
}
/// First line tells the caller what to do next:
/// OK complete, MORE also load the embedded list, SORT also load the page in
/// another order, PART some rows may still be missing.
/// An empty result means that nothing was readable.
pub fn folder(first:&[u8],embed:&[u8],sorted:&[u8])->String{
    let one=page(&String::from_utf8_lossy(first));
    let light=embedded(&String::from_utf8_lossy(embed));
    let two=page(&String::from_utf8_lossy(sorted));
    let status=match (&one,&light,&two){
        (None,None,None)=>return String::new(),
        (Some(p),_,_) if p.ids.len()<BATCH=>"OK",
        (_,None,None)=>"MORE",
        (None,_,_)=>"PART",
        (Some(p),l,t)=>{
            let all:HashSet<&str>=l.iter().flat_map(|(v,k)|v.iter().map(|f|f.id.as_str()).chain(k.iter().map(String::as_str))).collect();
            let known=|id:&String|p.links.contains(id)||t.as_ref().is_some_and(|t|t.links.contains(id));
            let hidden=l.is_none()||p.list.iter().any(|f|!all.contains(f.id.as_str())&&p.ids.contains(&f.id));
            let unresolved=l.as_ref().is_some_and(|(_,k)|k.iter().any(|i|!known(i)));
            // Two orders that share a row have met, so nothing lies between them.
            if !(hidden||unresolved)||t.as_ref().is_some_and(|t|!t.ids.is_disjoint(&p.ids)){"OK"}
            else if t.is_none(){"SORT"} else {"PART"}
        }
    };
    let mut all:Vec<Item>=Vec::new();let mut seen:HashMap<String,usize>=HashMap::new();let mut skip=HashSet::new();
    for p in [one,two].into_iter().flatten(){
        skip.extend(p.links);
        for f in p.list{if !seen.contains_key(&f.id){seen.insert(f.id.clone(),all.len());all.push(f);}}
    }
    for f in light.map(|l|l.0).unwrap_or_default(){
        if skip.contains(&f.id){continue}
        match seen.get(&f.id){
            Some(&i)=>if all[i].key.is_empty(){all[i].key=f.key},
            None=>{seen.insert(f.id.clone(),all.len());all.push(f);}
        }
    }
    all.sort_by(|x,y|y.folder.cmp(&x.folder).then_with(||natural(&x.title,&y.title)));
    let mut out=String::from(status);
    for f in &all{out.push_str(&format!("\n{}\t{}\t{}\t{}",if f.folder{'D'}else{'V'},f.id,f.key,f.title));}
    out
}
#[cfg(test)]
mod tests{
    use super::*;
    fn row(href:&str,kind:&str,title:&str)->String{
        format!("<div class=\"flip-entry\" id=\"entry-x\" tabindex=\"0\"><div class=\"flip-entry-info\"><a href=\"{href}\" target=\"_blank\"><img src=\"https://drive-thirdparty.googleusercontent.com/16/type/{kind}\" alt=\"\"/><div class=\"flip-entry-title\">{title}</div></a></div></div>")
    }
    fn ivd(rows:Vec<Value>)->String{
        let js=serde_json::json!([rows]).to_string();
        format!("<script>window['_DRIVE_ivd'] = '{}';</script>",js.replace('\\',"\\\\").replace('\'',"\\'").replace('"',"\\x22").replace('/',"\\/"))
    }
    fn video(i:usize)->Value{serde_json::json!([format!("abcdefghij{i}"),null,format!("Tập {i}"),"video/mp4"])}
    fn view(r:std::ops::RangeInclusive<usize>)->String{
        let mut h=String::from("<div class=\"flip-entries\">");
        for i in r{h+=&row(&format!("https://drive.google.com/file/d/abcdefghij{i}/view?usp=drive_web&amp;resourcekey=0-k"),"video/mp4",&format!("Tập {i}"));}h
    }
    fn head(s:&str)->(&str,usize){(s.lines().next().unwrap_or(""),s.lines().count().saturating_sub(1))}
    #[test]fn all_rows(){
        let small=ivd((1..=49).map(video).collect());assert_eq!(head(&folder(small.as_bytes(),b"",b"")),("OK",49));
        let cut=ivd((1..=50).map(video).collect());assert_eq!(head(&folder(cut.as_bytes(),b"",b"")),("MORE",50));
        let mut h=view(1..=320);
        h+=&row("https://drive.google.com/drive/folders/folder00000001","application/vnd.google-apps.folder","Phần &#39;2&#39; &amp; 3");
        h+=&row("https://docs.google.com/document/d/abcdefghijkl/edit","application/vnd.google-apps.document","Ghi chú");
        let r=folder(cut.as_bytes(),h.as_bytes(),b"");let l:Vec<&str>=r.lines().collect();
        assert_eq!(head(&r),("OK",321));
        assert_eq!(l[1],"D\tfolder00000001\t\tPhần '2' & 3");
        assert_eq!(l[2],"V\tabcdefghij1\t0-k\tTập 1");
        assert!(l[11].ends_with("Tập 10"));
    }
    #[test]fn owner_hides_downloads(){
        let cut=ivd((1..=50).map(video).collect());
        let e=view(10..=60);assert_eq!(head(&folder(cut.as_bytes(),e.as_bytes(),b"")),("SORT",60));
        let meet=ivd((25..=74).map(video).collect());assert_eq!(head(&folder(cut.as_bytes(),e.as_bytes(),meet.as_bytes())),("OK",74));
        let apart=ivd((80..=129).map(video).collect());assert_eq!(head(&folder(cut.as_bytes(),e.as_bytes(),apart.as_bytes())).0,"PART");
    }
    #[test]fn shortcut(){
        let mut a=vec![Value::Null;132];
        a[0]="shortcut000001".into();a[2]="Phim lẻ".into();a[3]=SHORTCUT.into();a[131]=serde_json::json!(["target00000001",null,FOLDER]);
        let html=ivd(vec![a.into(),serde_json::json!(["video000000001",null,"a \"x\" 'y'.MKV","x/y"]),serde_json::json!(["doc00000000001",null,"b.pdf","application/pdf"])]);
        assert_eq!(folder(html.as_bytes(),b"",b""),"OK\nD\ttarget00000001\t\tPhim lẻ\nV\tvideo000000001\t\ta \"x\" 'y'.MKV");
    }
    #[test]fn bad(){
        assert_eq!(folder(b"<html>login</html>",b"",b""),"");
        assert_eq!(folder(b"",b"<div class=\"flip-entries\"></div>",b""),"PART");
        assert!(link("https://drive.google.com.evil.org/file/d/abcdefghijk/view").is_none());
        assert_eq!(unescape("a & b &bad; &#x1F3AC;&"),"a & b &bad; 🎬&");
    }
    #[test]fn order(){assert_eq!(natural("Tập 02","tập 10"),Ordering::Less);assert_eq!(natural("a","a1"),Ordering::Less);}
}
