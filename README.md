# Vela TV 1.7

## Mới

- **Cài đặt** nằm ở trang chủ, gom theo nhóm: Phát video, Kho phim, Truyền hình, Điện thoại và sao lưu, Trình duyệt. Trang chủ có hai tab: **Trang chủ** (xem tiếp, truyền hình, yêu thích) và **Phim**; trong tab Phim, nút **Bộ sưu tập** mở các bộ lọc 4K, HDR, Remux, Đã xem.
- **☰ → Báo lỗi**: 20 lần lỗi gần nhất kèm phiên bản, chụp ảnh gửi đi là đủ. Địa chỉ chỉ ghi tên máy chủ.
- **Sao lưu**: Cài đặt → Điện thoại và sao lưu → quét QR, tải tệp về điện thoại; chọn lại tệp đó để khôi phục sau khi cài lại.
- Có bản mới thì hiện nút **⬆ Bản …** cạnh ☰ (hỏi GitHub tối đa 6 giờ một lần).
- Trước khi phát hành, GitHub mở app trên máy ảo Android TV và đi qua các màn chính (`tests/smoke.sh`); văng app thì không phát hành. Ảnh màn hình nằm trong Artifacts `smoke-shots`.

Trình duyệt web, xem phim Google Drive / OneDrive và truyền hình cho Android TV 8 trở lên, điều khiển bằng remote.

## Sử dụng 1.6

- Trên Sony X85L, chọn bản đầy đủ để có VLC dự phòng. Bản Lite bỏ thư viện giải mã VLC, vẫn dùng Rust và Media3.
- Vào Cài đặt để bật Chỉ bản gốc Drive. Khi không lấy được tệp, hãy dùng tài khoản có quyền đọc và tải. Không tăng độ phân giải của phim gốc. Giữ OK trên phim trong kho để kiểm tra HTTP Range, đổi nguồn, đánh dấu đã xem hoặc tra cứu TMDB. Đổi Google sử dụng bộ chọn tài khoản có sẵn trên thiết bị.
- Giữ trái/phải khi ẩn thanh phát để tăng bước tua từ 10 giây đến 5 phút. Tua gần khung hình chính có thể lệch vài giây. Bấm INFO để theo dõi mạng, bộ đệm và độ phân giải. Tập tiếp theo có đếm ngược 10 giây khi có dữ liệu cùng thư mục.
- Kho phim tìm kiếm không dấu theo từng từ và gộp phiên bản theo tên. Nhãn 4K/HDR/Remux dựa trên tên tệp, không thay thế thông số trong INFO. Phim mới được tính từ lúc quét kho. Có thể bật quét thư mục ghim khi mở ứng dụng, cách nhau ít nhất 6 giờ. Dữ liệu chỉ gồm thư mục đã lập chỉ mục.
- Tên phim chỉ gửi đến TMDB khi bấm tra cứu và đã nhập API Read Access Token. Thông tin từ kết quả đầu tiên có thể sai với phim trùng tên. This product uses the TMDB API but is not endorsed or certified by TMDB.
- NAS nhận URL tệp WebDAV HTTPS trực tiếp hoặc SMB khách trên IPv4 riêng bằng VLC. Không nhập mật khẩu vào URL. Khả năng phát SMB phụ thuộc cấu hình máy chủ và VLC.
- Remote điện thoại hỗ trợ vuốt theo hướng, chạm OK, âm lượng nếu thiết bị cho phép và chọn từ lịch sử/yêu thích sau khi xác nhận trên TV. Chỉ dùng với Wi-Fi riêng tin cậy vì kết nối QR dùng HTTP nội bộ.
- Với TV, OK để chọn hẹn dừng phát. Bộ hẹn giờ kết thúc màn hình xem, không tắt nguồn thiết bị. Nguồn ưu tiên dựa trên độ trễ mở, độ phân giải và lỗi gần đây. Cập nhật danh sách TV tải lại danh sách trực tuyến đã chọn.
- Liệt Diễm mở trên trang phát chính thức của iQIYI. Trang có thể yêu cầu tài khoản hoặc ứng dụng riêng.

## Cấu trúc

- `native/` viết bằng Rust: đọc thư mục Drive, đọc danh sách M3U, nhận diện link luồng gốc, lọc quảng cáo, phân loại URL, tính bộ đệm.
- `app/` là lớp giao diện mỏng gọi API của Android: WebView, Media3 (giải mã phần cứng), LibVLC dự phòng, OkHttp.

## Phim Drive và độ phân giải

Vela thử tệp gốc công khai trước, giữ cookie tải tạm trong RAM cho trình phát và thao tác tua. Khi Drive từ chối, chọn **Bản gốc · Google** để mở đúng phim bằng tài khoản có quyền tải. Vela dùng Drive API, kiểm tra quyền và gửi khóa tài nguyên nếu liên kết có khóa. Cần cấu hình OAuth như bên dưới. Hạn mức Drive vẫn áp dụng. **Xem trước** chỉ mở khi bạn chọn và có thể giảm độ phân giải.

Khi phát bằng Media3, ứng dụng báo kích thước hình của luồng video nếu có. Bấm ↑ để xem thông tin. Chất lượng phụ thuộc tệp nguồn và bộ giải mã.

## Có gì mới ở 1.5

- Logo cho từng kênh, lấy theo mã kênh công khai của iptv-org (`tools/logos.py` tạo lại bảng địa chỉ).
- Lịch phát sóng tự nạp hai lần mỗi ngày, khớp theo mã hoặc tên kênh, có thanh tiến độ. Bấm INFO để xem các chương trình sắp tới.
- Ảnh bìa cho phim và thư mục Drive, hàng *Tiếp tục xem* ở trang chủ. Ảnh lưu trên TV tối đa 60 MB.
- Danh mục HHTQ 4K có sẵn khi mở ứng dụng lần đầu.

## Sửa đổi ngày 26/12

- Truyền hình không còn hiện trang web của đài, link của đài được lấy ngầm; phím Phát/Dừng dùng được khi xem TV.
- Phim mở từ mục Tài khoản được nhớ chỗ xem và hiện ở *Tiếp tục xem*.
- Trình duyệt có con trỏ điều khiển bằng phím mũi tên (nút *Chuột*).
- Phim đang xem dở được gửi lên hàng "Xem tiếp" của màn hình chính TV, nếu TV cho phép.
- Phim Drive: sửa trang xác nhận tải tệp lớn; Google từ chối thì ghi lý do và cho chọn nguồn.
- `tests/` chạy tự động trước khi build ra APK.
- Trang chủ có hàng *Phim thuyết minh*: kênh YouTube của iQIYI và YOUKU, mở bằng ứng dụng YouTube trên TV (danh sách ở `Dubbed.java`).

## Có gì mới ở 1.4

**Google Drive**
- Hiện đủ mục trong thư mục. Trang Drive chỉ trả 50 mục đầu, Vela ghép thêm danh sách nhúng khi thư mục lớn hơn. Nếu Google vẫn giấu bớt, đầu danh sách sẽ ghi "Chưa đủ".
- Danh sách đã lưu hiện ngay, sau đó luôn đối chiếu lại với Drive.
- Tệp bị chủ sở hữu tắt tải xuống hoặc hết lượt tải có thể mở bằng trình phát chính thức của Drive.
- Mục Tài khoản duyệt được Drive của tôi, Được chia sẻ với tôi, Bộ nhớ dùng chung và cây thư mục OneDrive. Phiên Google tự nối lại.

**Truyền hình**
- Kênh phát bằng link IPTV. Khi mọi link lỗi, kênh có sẵn lấy link từ trang chính thức của đài; trang chạy ngầm, không hiện lên. Đang xem mà khựng, Vela nối lại đúng nguồn đó một lần rồi mới sang nguồn kế. Không vượt DRM, đăng nhập hay giới hạn vùng.
- Đài miễn phí: chọn nhóm trong Truyền hình → "＋ Đài miễn phí". Có sẵn Đài tỉnh, Tin tức quốc tế; thêm được Hàn, Nhật, Trung, Đài Loan, Thái, Singapore, Pháp, Đức, Anh, Mỹ, Úc. Danh sách lấy từ kho công khai iptv-org, tự làm mới ba ngày một lần, bỏ các máy chủ phát lại đã biết. Đài không phát được bị làm mờ trong 24 giờ.
- Kênh chia nhóm VTV, HTV, Vĩnh Long, SCTV, VTC, Quốc gia và Hà Nội, Đài tỉnh. Kênh trùng tên được gộp thành một, giữ tất cả nguồn (có sẵn, kho công khai, M3U bạn nhập). Nguồn lỗi thì tự sang nguồn kế, nguồn chạy tốt được nhớ cho lần sau. OK → *Chọn nguồn* để đổi tay.
- Nhập M3U tối đa 400 kênh HTTPS, tự mở danh sách `.m3u` lồng nhau. Dán link `.m3u` vào thanh địa chỉ cũng được.

**Băng thông**
- Chất lượng kênh: Tiết kiệm (tối đa 720p), Tự động (mặc định), Cao nhất. Đổi trong menu khi đang xem.
- Tải riêng APK ARM32 / ARM64 khi cập nhật thay vì bản chung.

**Cập nhật**
- Bấm ☰ → Cập nhật để kiểm tra phiên bản. Khi tải xong Vela kiểm tra SHA-256, phiên bản và chữ ký trước khi cài.

**Sony BRAVIA (65X85L)**
- Bộ đệm phim 4K tới 96 MiB khi TV còn đủ RAM, kênh TV 32 MiB. Khớp tần số quét, HDR và Dolby Vision do bộ giải mã của TV xử lý.
- Ghép tay cầm, bàn phím hay đổi chế độ màn hình không làm phim chạy lại từ đầu.

## Phát hành tự động

Mỗi lần đẩy lên nhánh `main`, GitHub Actions biên dịch, ký và tạo Release `v1.6.N`. Chọn Cập nhật trên TV để tải bản mới. Cần bốn secret trong *Settings → Secrets and variables → Actions*:

| Tên | Nội dung |
| --- | --- |
| `VELA_KEYSTORE_B64` | Tệp keystore mã hóa base64 |
| `VELA_STORE_PASSWORD` | Mật khẩu keystore |
| `VELA_KEY_ALIAS` | Tên khóa |
| `VELA_KEY_PASSWORD` | Mật khẩu khóa |

Thiếu secret thì workflow chỉ tạo APK thử trong Artifacts. Android chỉ cho cài đè khi cùng khóa ký, vì vậy hãy sao lưu keystore và không bao giờ đưa nó vào kho mã.

## Kết nối tài khoản

- **Google**: bật Drive API trong Google Cloud, thêm quyền `drive.readonly`, tạo OAuth client loại Android với package `vn.vela.tv` và SHA-1 hiện ở *Tài khoản → Cấu hình*. TV cần Google Play Services. Đổi khóa ký thì phải thêm SHA-1 mới. SHA-1 của khóa phát hành hiện tại: `36:0E:73:A2:03:0B:C4:1D:6D:57:C3:EF:B0:42:AC:D2:11:A3:81:D1`. Trạng thái *Testing* chỉ cho quyền 7 ngày rồi phải đồng ý lại; bấm *Publish app* để khỏi lặp (dùng riêng thì Google không bắt xác minh, chỉ hiện cảnh báo).
- **OneDrive**: tạo ứng dụng trong Microsoft Entra, bật *Allow public client flows*, quyền `Files.Read`, nhập Client ID vào *Tài khoản → Cấu hình*.

## Điều khiển

- Phim: OK phát/dừng, ← → tua, ↑ thông tin, ↓ hoặc Menu tùy chọn, Back thoát.
- TV: CH +/− hoặc các phím mũi tên đổi kênh trong nhóm đang chọn, 0–9 nhập số, OK mở tùy chọn, giữ OK trong danh sách để thêm yêu thích.
- Trình phát Drive: phím Phát/Dừng, Back về thư mục.

## Build

Cần JDK 17, Gradle 8.11.1, Rust, Android SDK 35 và NDK 27.3.13750724.

```bash
export ANDROID_HOME=/duong/dan/sdk
bash build.sh        # APK nằm trong dist/
```

Kiểm tra riêng phần Rust: `cd native && cargo test`.

Giấy phép thư viện nằm trong `licenses/`.
