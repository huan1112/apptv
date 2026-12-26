# Bàn giao Vela TV

Cập nhật: 26/12/2026 · bản 1.5 · gói `vn.vela.tv` · nhánh `main`

## Cách build

Cần JDK 17, Gradle 8.11 trở lên, Rust stable và Android SDK gồm `platforms;android-35`, `build-tools;35.0.0`, `ndk;27.3.13750724`.

```
export ANDROID_HOME=/đường/dẫn/sdk
bash build.sh          # ra dist/VelaTV-<bản>.apk, -ARM64.apk, -ARM32.apk
(cd native && cargo test)
```

- Biến ký: `VELA_KEYSTORE`, `VELA_STORE_PASSWORD`, `VELA_KEY_ALIAS`, `VELA_KEY_PASSWORD`. Chủ dự án giữ khóa. Không đưa khóa hay mật khẩu vào kho.
- Biến phiên bản: `VELA_NAME`, `VELA_CODE`. Mặc định 1.5 và 18.
- `tests/*.java` là chương trình `main`; `tests/AllTest.java` gọi tất cả bằng JUnit. `build.sh` chạy chúng (và `cargo test`) trước khi đóng gói, lỗi thì không phát hành. Thêm kiểm thử mới thì thêm một dòng trong `AllTest`.
- `python3 tools/logos.py` tạo lại `app/src/main/assets/logos.txt`.

## Cấu trúc

- `native/src`: lõi Rust đọc trang Drive, M3U, kho đài miễn phí.
- `Browser` trang chủ và trình duyệt; `Guest`, `LibraryPanel`, `Index`, `Catalog` cho Drive; `Cinema`, `VlcScreen` phát phim.
- `LiveTV` màn truyền hình; `TvBook` danh sách kênh, gộp nguồn, nhóm, lịch phát; `Channels` 18 kênh có sẵn.
- `HiddenPage` đọc link luồng từ trang của đài mà không hiện trang (chỉ khi link IPTV hỏng, kênh có sẵn).
- `Recovery` nối lại nguồn TV; `CloudRef` địa chỉ phim tài khoản trong lịch sử; `Pointer`, `Steer` con trỏ; `HomeRow` hàng xem tiếp của TV.
- `Art`, `Poster`, `Watch`, `Shelf`: ảnh và các hàng ở trang chủ. `Updates`, `Release`: cập nhật trong ứng dụng.

## Đã xong

- Drive đọc đủ mục con (đã thử thư mục 124 mục, trước chỉ thấy 50). Phim bị chủ tắt tải thì mở bằng trình phát chính thức của Google.
- Một kênh nhiều nguồn, nhóm VTV, HTV, Vĩnh Long, SCTV, đài tỉnh; tự đổi nguồn khi lỗi. Kho đài miễn phí từ iptv-org.
- Logo kênh, lịch phát tự nạp, ảnh bìa phim, hàng Tiếp tục xem, danh mục HHTQ 4K, giao diện mới.
- Bộ đệm lớn hơn cho Sony BRAVIA.
- Cập nhật trong ứng dụng: đã thử trọn vẹn 1.4 lên 1.4.1 trên máy ảo với máy chủ giả lập GitHub, dữ liệu còn nguyên.
- GitHub Actions dựng được APK.

## Còn dở

1. **Chưa có bản phát hành nào.** Lượt CI gần nhất thiếu secret `VELA_KEYSTORE_B64`, `VELA_STORE_PASSWORD`, `VELA_KEY_ALIAS`, `VELA_KEY_PASSWORD`. Chủ dự án thêm trong Settings → Secrets and variables → Actions rồi chạy lại Actions. CI sẽ tạo `v1.5.N`, mã `100+N`.
2. Chưa thử trên TV Sony 65X85L thật.
3. Chưa xác nhận luồng truyền hình nào phát được: máy chủ dựng nhận lỗi 403 từ VTV và FPT, có thể do chặn theo vùng. Việc dò link gốc từ trang đài cũng chưa thử với luồng thật.
4. Chưa thử phát phim Drive, đăng nhập Google và OneDrive. SHA-1 của khóa ký mới cần thêm vào Google OAuth (xem trong Tài khoản → Cấu hình).
5. Logo mới thử bằng ảnh giả. Màn "Chọn nguồn" chưa xem được trên máy ảo.
6. Thử trên TV thật: con trỏ, hàng "Xem tiếp" ở màn hình chính (Google TV có thể không nhận app cài tay), phim tài khoản, phim Drive báo "Máy chủ trả về trang web": đã tái hiện ngày 26/12 với một tệp bị Google giới hạn lượt tải (xin cả tệp thì nhận trang "Quota exceeded", xin từng đoạn nhỏ vẫn được nên bước kiểm tra cũ lọt). App giờ kiểm tra giống trình phát và báo đúng lý do; không chia nhỏ yêu cầu để né giới hạn của Google. Trình phát Drive vẫn phát được tệp đó (tối đa 1080p, mất HDR). Muốn chắc có bản gốc: tạo bản sao vào Drive của mình rồi mở bằng Tài khoản (đã có sẵn, chưa thử trên TV vì cần cấu hình OAuth). Từ bản sau 1.5.13: Google giữ tệp gốc thì app tự mở trình phát Drive, không hỏi; bỏ bảng cảnh báo virus và bảng hỏi xem tiếp.
7. TV phát link IPTV, hỏng thì lấy link đài chạy ngầm (chưa thử với trang thật). Danh sách công khai iptv-org chủ yếu là máy chủ phát lại, bị `tv.rs` loại, nên một số kênh VTV/HTV có thể không còn link chạy được.

## Lỗi và điểm cần biết

- Nguồn lịch `epg.lat` ghi giờ Việt Nam kèm múi giờ `-0600`. `TvBook.local` sửa việc này cho mã kênh kết thúc bằng `.vn`. Ngày 26/12 nguồn không có lịch VTV1; HTV Thể Thao cũng chưa hiện lịch.
- `vnepg.site` không còn trả lịch và `lichphatsong.site` không kết nối được khi thử ngày 26/12.
- Lần đầu chuyển từ 1.3 phải gỡ ứng dụng cũ vì khóa ký đã đổi. Từ 1.4 trở đi cài đè được, miễn là giữ nguyên khóa.
- `versionName` phải trùng tag Release (không có chữ `v`), nếu không TV sẽ từ chối bản cập nhật.
- Nguồn phát lậu và nguồn bẻ khóa DRM được cố ý loại trong `native/src/tv.rs`, nên vài kênh chỉ có một nguồn.
- Kho công khai: `Catalog.java` chứa mã thư mục Drive, được đưa vào theo yêu cầu của chủ dự án.
