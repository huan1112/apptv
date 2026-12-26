package vn.vela.tv;
import java.util.*;
final class Catalog {
 static List<PublicDrive> read(String id){
  List<PublicDrive> result=new ArrayList<>();
  switch(id){
   case "18dpeUzn7emXhJ2pGNNgNXVHuHewF32xY":
    result.add(new PublicDrive("10IDSMuVqug0ishIDT69jj7xasae1QswC","","# Movie",true));
    result.add(new PublicDrive("1Wxdzwq0cV8TOTG7Cwztjr6f17MhrLvUj","","# Telegram @ThungGRP",true));
    result.add(new PublicDrive("1TuK1N1BF-Oi600-6ed46b9slimLZT9c1","","01 Kho Phim",true));
    result.add(new PublicDrive("1bUPUA-gP-1BZuaDsNRi1Iz80knNZTAid","","02 Kho Phim",true));
    result.add(new PublicDrive("13Td4e2sZkLsEfaYOt92UeW7GllX-a8eD","","03 Kho Phim",true));
    result.add(new PublicDrive("1eIH8uMjBZqVmp08zfnyRUMcN0nQApnli","","Phàm Nhân Tu Tiên Truyện",true));
    break;
   case "10IDSMuVqug0ishIDT69jj7xasae1QswC":
    result.add(new PublicDrive("1kRGxcM50pvfP3fGnjeiBnXTGzo-RNOsA","","Bạch Xà Thanh Xà",true));
    result.add(new PublicDrive("1W6HYa9gkot-Pruc_gabHLrJLVzB3XFR4","","Gantz:O",true));
    result.add(new PublicDrive("1aH7ovMNblyKlpHZ_E70hxiFzgB2djfxh","","Hùng Sư Thiếu Niên Movie",true));
    result.add(new PublicDrive("1zLbzodidg-eMQHrb0KF_8CuA-G37NcI0","","La Tiểu Hắc Chiến Ký",true));
    result.add(new PublicDrive("1tGA1F9w2yPEX-Ev80P-nn6-woqX6A_jm","","Liêu Trai Lan Nhược Tự 2025",true));
    result.add(new PublicDrive("1g67-HkrT-Hd-Nu5TtF0SqU4bCoiyh-xq","","Na Tra - Natra - Nezha",true));
    result.add(new PublicDrive("1-xhkEJBKwGc8An1KlRo2JQXZZpZa54wG","","Nhị Lang Thần Chi Thâm Hải Giao Long 2024",true));
    result.add(new PublicDrive("1j6XZd91B1sZuiuRgOVZbUM4nYOJF53a8","","Tiểu yêu quái núi lãng lãng Nobody",true));
    result.add(new PublicDrive("1qx0Q71aEcvr2nV-u3Oe9RHuO_H25AnbB","","Movie Y Lai Khắc Tư - Vô Vương Chi Thần - The Crownless God 2025 4K H265 TMPĐ_kimngonx5.mkv",false));
    break;
   case "1TuK1N1BF-Oi600-6ed46b9slimLZT9c1":
    result.add(new PublicDrive("1Zytm30p64XLeP8ezAuw2kqadzYNsjxok","","kimngonx5",true));
    break;
   case "1bUPUA-gP-1BZuaDsNRi1Iz80knNZTAid":
    result.add(new PublicDrive("14hN2jrHh8pmp2KSbb07MNBQXtKMNfa9O","","Đấu Phá Thương Khung",true));
    result.add(new PublicDrive("1tllbwAxGyTvabMR5gv2FCx3fjVUUDoTd","","Già Thiên 4K",true));
    result.add(new PublicDrive("1IbIdpZT5JG31DMC7eKILA0bNVaU57VpS","","Kiếm Lai 4K",true));
    result.add(new PublicDrive("1kT63riAaZJXG9c0drWRtMfBPjxwbMGYe","","Mục Thần Ký 4K",true));
    result.add(new PublicDrive("1LW9pt1pvC2AqCbVmm6bmkHkxmjFQZDm9","","Nhất Trảm Thương Khung 4K",true));
    result.add(new PublicDrive("1xuxXqTM9Zc8CFcQJ5Nz5MZszHdTAP8qU","","Phàm Nhân Tu Tiên 4K",true));
    result.add(new PublicDrive("1t3FCd7oKC3FMmnorpMrbVcmeA3Y7RWXZ","","Quang Âm Chi Ngoại 4K",true));
    result.add(new PublicDrive("14o2y0J7DMfzxfI8KRUGx67Jtih0DArJP","","Thần Tài Đậu Chiêm Long 4K",true));
    result.add(new PublicDrive("12H1uGLfcujfAeIwyk71P1SvPvCaqUCpC","","Thương Nguyên Đồ",true));
    result.add(new PublicDrive("1LEmD4CfnAl44c9IBBfN7x2SsaAwYSEMP","","Tiên Nghịch 4K",true));
    result.add(new PublicDrive("1q76PG7RmGmBJGT3ixLDOxrfLFlG0V_me","","Trạch Thiên Ký",true));
    break;
  }
  return result;
 }
}
