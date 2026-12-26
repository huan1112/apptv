//! cargo run --example folder -- page.html [embed.html] [sorted.html]
fn main(){
    let f=|n:usize|std::env::args().nth(n).map(|p|std::fs::read(p).expect("file")).unwrap_or_default();
    println!("{}",vela::drive::folder(&f(1),&f(2),&f(3)));
}
