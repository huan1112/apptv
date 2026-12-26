//! cargo run --example free -- list.m3u [names|separated] [home]
fn main(){
    let a:Vec<String>=std::env::args().collect();
    println!("{}",vela::tv::free(&std::fs::read_to_string(&a[1]).unwrap(),"g",a.get(2).map_or("",|s|s),a.get(3).is_some()));
}
