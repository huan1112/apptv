// One line per title, one JNI round trip per batch. No regular expression engine.
pub fn stride(ms:i64)->i32{
    match ms { ..=799=>10,800..=1999=>30,2000..=4499=>60,_=>300 }
}
pub fn score(ms:i64,height:i32,errors:i32)->i32{
    (height.clamp(0,2160)*2+3000-(ms.clamp(0,15000)/3) as i32-errors.clamp(0,10)*2500).clamp(-30000,7500)
}
fn fold(c:char)->char{
    match c {
        'à'|'á'|'ạ'|'ả'|'ã'|'â'|'ầ'|'ấ'|'ậ'|'ẩ'|'ẫ'|'ă'|'ằ'|'ắ'|'ặ'|'ẳ'|'ẵ'=>'a',
        'è'|'é'|'ẹ'|'ẻ'|'ẽ'|'ê'|'ề'|'ế'|'ệ'|'ể'|'ễ'=>'e',
        'ì'|'í'|'ị'|'ỉ'|'ĩ'=>'i',
        'ò'|'ó'|'ọ'|'ỏ'|'õ'|'ô'|'ồ'|'ố'|'ộ'|'ổ'|'ỗ'|'ơ'|'ờ'|'ớ'|'ợ'|'ở'|'ỡ'=>'o',
        'ù'|'ú'|'ụ'|'ủ'|'ũ'|'ư'|'ừ'|'ứ'|'ự'|'ử'|'ữ'=>'u',
        'ỳ'|'ý'|'ỵ'|'ỷ'|'ỹ'=>'y','đ'=>'d', _=>c
    }
}
fn title(s:&str)->String{
    let plain:String=s.chars().flat_map(char::to_lowercase)
        .filter(|c|!('\u{300}'..='\u{36f}').contains(c)).map(fold).collect();
    let words:Vec<_>=plain.split(|c:char|!c.is_alphanumeric()).filter(|x|!x.is_empty()).collect();
    let mut clean=Vec::new();
    let mut mask=0;
    for w in &words {
        match *w {
            "4k"|"2160p"|"uhd"|"2160"=>mask|=1,
            "hdr"|"hdr10"|"hlg"|"dv"|"dovi"=>mask|=2,
            "remux"=>mask|=4,
            "1080p"|"1080"|"fhd"=>mask|=8,
            "720p"|"mkv"|"mp4"|"avi"|"webdl"|"hevc"|"x265"|"x264"|"bluray"|"h265"|"h264"|"m4v"=>(),
            _=>clean.push(*w)
        }
    }
    let key=words.join(" ");
    let base=if clean.is_empty(){key.clone()}else{clean.join(" ")};
    format!("{key}\t{base}\t{mask}")
}
pub fn catalog(raw:&str)->String{raw.split('\n').map(title).collect::<Vec<_>>().join("\n")}
#[cfg(test)]
mod checks{
    use super::*;
    #[test] fn accents(){assert_eq!(title("ĐẠI.ĐƯỜNG 2024 4K HDR REMUX.mkv"),"dai duong 2024 4k hdr remux mkv\tdai duong 2024\t7");}
    #[test] fn groups(){assert_eq!(title("A.S01E02.1080p.mp4").split('\t').nth(1),Some("a s01e02"));assert_eq!(catalog("a\n\nb").lines().count(),3);}
    #[test] fn remote(){assert_eq!([0,800,2000,4500].map(stride),[10,30,60,300]);}
    #[test] fn rank(){assert!(score(800,1080,0)>score(5000,1080,1));assert!(score(1000,2160,0)>score(1000,720,0));}
}

// Increase the forward window after remote seeking only with spare bandwidth.
// The Android allocator independently enforces its per-device byte budget.
pub fn ahead(base:i32,net:i64,rate:i64,seek:bool,mb:i32)->i32{
    if !seek || mb<32 || rate<=0 || net<rate.saturating_mul(2){return base}
    (base+if mb>=64{8}else{4}).min(30)
}
#[test]
fn seek_window(){
    assert_eq!(ahead(12,200,100,true,64),20);
    assert_eq!(ahead(12,199,100,true,64),12);
    assert_eq!(ahead(12,300,100,false,64),12);
    assert_eq!(ahead(12,300,100,true,12),12);
    assert_eq!(ahead(30,300,100,true,96),30);
}
