# Nova LEHA Browser 1.3.0

**by Le Ha**

Trình duyệt Android nhanh, riêng tư, hỗ trợ chia nhiều màn hình trong một cửa sổ, mỗi màn có proxy IP riêng, kèm trợ lý AI.

*A fast, private Android browser with multi-pane split screen, a separate proxy IP per pane and a built-in AI assistant.*

---

## Tính năng chính

### Chia màn hình & proxy
- Chia 1/2/3/4 màn (ngang, dọc, lưới) trong một màn hình, thanh chia kéo để đổi kích thước.
- Mỗi màn chọn proxy riêng (HTTP/HTTPS/SOCKS5, có user/pass), kiểm tra IP từng màn.
- Tách phiên đăng nhập mỗi màn (cookie và bộ nhớ riêng, dùng WebView multi-profile).
- Nhập danh sách proxy hàng loạt: `host:port`, `host:port:user:pass`, `socks5://user:pass@host:port`.
- Nhấn giữ liên kết → **Mở ở bên cạnh**; khi đang chia màn, liên kết mở ở màn đối diện.
- **Lưu cặp tab ra Trang chủ** và mở lại đúng trái/phải.

### Tab
- Trình quản lý tab tự cuộn tới tab hiện tại, hoàn tác sau khi đóng, mở lại tab đã đóng.
- Đóng băng tab nền sau 3 phút để tiết kiệm bộ nhớ.
- Tab ẩn danh, vuốt thanh địa chỉ để đổi tab, nhấn giữ nút quay lại để xem lịch sử.

### Chặn quảng cáo (3 lớp)
- Chặn theo tên miền, theo đường dẫn và ẩn phần tử bằng CSS; bật/tắt theo từng trang.
- Bộ lọc EasyList, EasyPrivacy, ABPVN (và các danh sách bổ sung), cập nhật trong ứng dụng.
- Lá chắn: xem thành phần đã chặn (tên miền + quy tắc), chạm để cho phép và tải lại.
- Chọn phần tử trực quan để ẩn (↑/↓, Thử ẩn, + Thêm nhiều vùng).
- Danh sách chặn riêng 2 tab (Liên kết/Frame và CSS), nhập/xuất `.txt`.
- Bỏ qua quảng cáo và đoạn tài trợ YouTube; chặn tự mở ứng dụng ngoài và tệp `.apk`; HTTP → HTTPS.

### Phương tiện
- Phát hiện MP4/M3U8, chọn chất lượng, tải luồng HLS; lọc video nhỏ; cảnh báo dữ liệu di động.
- Toàn màn hình: phóng to 1.0–3.0x, vuốt tua/âm lượng/độ sáng; phát nền, hình trong hình.
- Tốc độ phát, nhấn giữ để hẹn giờ tắt 15/30/60 phút (hiển thị trong thông báo), nhớ tốc độ theo trang.

### Công cụ
- Trợ lý AI (Gemini): tóm tắt, ý chính, dịch, giải thích đoạn chọn, kiểm chứng, tóm tắt liên kết.
- Đọc to bài viết (giọng theo ngôn ngữ, tô sáng và cuộn), chế độ đọc (Sáng/Sepia/Tối).
- Chụp cả trang tới 16.000px, lưu PDF, tìm trong trang, xem mã nguồn, dịch trang.
- User-Agent máy tính/iPad/tùy chỉnh theo từng trang, DNS qua HTTPS (1.1.1.1…).

### Giao diện & dữ liệu
- Thanh địa chỉ trên/dưới, 3 chiều cao, tùy chọn nút; trang chủ có lối tắt, cặp tab, ghi chú, thu gọn thành bong bóng.
- Chế độ tối theo lịch, giữ sáng theo trang, màu chủ đạo, hình nền; tiếng Việt/English.
- Dấu trang nhiều cấp, nhập `.html` từ Chrome/Edge; khóa PIN/vân tay; tự xóa khi thoát; sao lưu và khôi phục tệp mã hóa `.nova`, nhập JSON 1.0.0.

---

## Biên dịch

Yêu cầu: JDK 17, Android SDK (platform 35, build-tools 35.0.0).

```bash
# bản debug
./gradlew assembleDebug

# bản release đã ký: tạo keystore.properties ở thư mục gốc
#   storeFile=nova-leha-release.jks
#   storePassword=...
#   keyAlias=novaleha
#   keyPassword=...
./gradlew assembleRelease
```

APK nằm ở `app/build/outputs/apk/`.

> `keystore.properties` và tệp `.jks` đã có trong `.gitignore`, không đưa lên GitHub.

## Hướng dẫn bản 1.3.0

Gói Android `com.leha.nova`, versionCode 130, từ Android 8. Cài đè bản cũ cùng chữ ký để giữ dữ liệu. Tránh gỡ ứng dụng khi muốn giữ hồ sơ đăng nhập trên máy.

### Dùng nhiều tài khoản

- Chạm ảnh đại diện hình tròn trên thanh địa chỉ hoặc vào **Menu → Hồ sơ**. Trong chế độ chia màn, chạm số màu của một ô rồi chọn **Hồ sơ**. Bốn nhóm có sẵn tương ứng với bốn vị trí nhanh khi mới cài. Dùng **Thêm hồ sơ** để tạo thêm nhóm, nhập tên và chọn màu. Nhấn giữ một thẻ để sửa. Hồ sơ chỉ lưu trên thiết bị.
- Chọn một hồ sơ để dùng tại ô hiện tại. Nếu hồ sơ đã hiển thị trong ô khác, ứng dụng chuyển trọng tâm sang đó. Tạo hồ sơ phụ cho mỗi tài khoản trên cùng một website. Đăng nhập lần đầu trong từng hồ sơ. Khi WebView hỗ trợ nhiều hồ sơ, cookie và bộ nhớ trang của từng hồ sơ riêng biệt. Các hồ sơ bổ sung luôn yêu cầu WebView hỗ trợ tính năng này. Với bốn nhóm có sẵn, hãy giữ **Tách phiên đăng nhập** bật và mở lại tab trong chế độ tách nếu đã từng tắt. Khi WebView không hỗ trợ, bốn nhóm này dùng chung cookie và ứng dụng hiện cảnh báo.
- Mỗi hồ sơ có nhóm tab, dấu trang, lịch sử, quyền tiện ích, gán proxy, mức thu phóng và User-Agent riêng. Dấu trang và lịch sử từ bản 1.2 chưa có nhãn sẽ vào hồ sơ đầu tiên. Khi bật khôi phục tab, ứng dụng lưu các URL thường của cả nhóm đang ẩn. Không lưu tab ẩn danh. Việc khôi phục trang sau khi đóng ứng dụng có thể làm mất biểu mẫu chưa gửi hoặc trạng thái phát.
- Tùy chọn **Xác thực khi mở hồ sơ** dành cho các hồ sơ thêm mới. Dùng khóa màn hình hoặc sinh trắc học đã đăng ký trên máy. Khi ra nền ngoài PiP, hồ sơ có khóa được đưa về danh sách chờ. Đây là lớp chặn khi chuyển hồ sơ. Tên và màu vẫn hiện. Khóa không mã hóa riêng các tệp và không thay thế khóa ứng dụng. Nên bật khóa toàn ứng dụng để bảo vệ cả bốn nhóm ban đầu và dữ liệu dùng chung. Thông tin khóa không đi theo tệp sao lưu.
- Tối đa bốn ô hoạt động đồng thời. Số hồ sơ bổ sung phụ thuộc bộ nhớ, dung lượng và WebView. Các ô dùng chung Android, IP mặc định, ghi chú, thư viện bộ sưu tập, trang chủ, tệp tải, danh sách máy chủ proxy và cài đặt chung. Dùng dịch vụ tự điền của Android cho mật khẩu. Ứng dụng không sao chép mật khẩu hay cookie sang thiết bị khác. Trang web có thể giới hạn đăng nhập trong WebView hoặc yêu cầu xác thực lại.

### Điều khiển nhanh

- **Menu** dùng icon và nhãn ngắn. Chạm biểu tượng hai thanh ngang cạnh nút Cài đặt để chọn danh sách nhỏ, danh sách lớn, hai dòng, ba dòng hoặc lưới mở rộng. Với hai hoặc ba dòng, vuốt ngang để xem tiếp. Ứng dụng ghi nhớ kiểu đã chọn.
- **Bảng bên** mở bằng số tab hoặc nút Bảng bên trên trang chủ. Dải icon dọc mở quản lý tab, bố cục, ghi chú, bộ sưu tập, dấu trang, lịch sử và Gemini. Màn hình rộng từ 760 dp có thể ghim bảng bên cạnh trang.
- **Chia màn** cho phép dùng một đến bốn ô trình duyệt. Chọn sơ đồ, kéo vạch chia để chỉnh tỷ lệ 15–85%. Mỗi ô có số màu cố định, thanh địa chỉ, nhóm tab, lịch sử quay lại của WebView, mức zoom theo tên miền và thiết bị riêng. Chạm số màu để mở tùy chọn ô. Nếu ô hẹp, các lệnh ẩn bớt vẫn dùng được từ đây. Chạm nút góc phải để phóng to và trở về bố cục cũ. Bấm giữ nút này để ẩn ô. Các nút dưới màn hình tác động đến ô đang có viền màu.
- Trong bảng bên, chọn số màu của ô đang ẩn để đưa cả nhóm tab trở lại vị trí hiện tại. Chọn số của ô đang hiển thị để chuyển trọng tâm. Khi ô đủ rộng và cao, các tab còn xuất hiện thành dải cuộn ngang. **Đóng tất cả** trong trình quản lý tab chỉ đóng các tab của nhóm hiện tại. Mở trang cạnh bên tạo bản sao URL trong hồ sơ đích.
- **Tách đăng nhập** bật mặc định cho các tab mới khi Android System WebView hỗ trợ nhiều hồ sơ. Nếu xuất hiện cảnh báo dùng chung cookie, hãy cập nhật WebView và khởi động lại. Không dùng các ô cho nhiều tài khoản cần cách ly khi có cảnh báo. Đây là các hồ sơ trình duyệt trong một ứng dụng Android. Hệ điều hành, thông tin thiết bị thật, IP mặc định, danh sách tải, ghi chú, dữ liệu trang chủ và quyền ứng dụng vẫn dùng chung.
- **Thiết bị** đổi User-Agent của ô hoặc một website trong ô đó. Có các lựa chọn máy tính, iPad, điện thoại gập, iPhone, Pixel 9, Galaxy S24 và chuỗi tùy chỉnh. **Zoom** từ 50 đến 250% theo bước 5%. Trang có bố cục cố định có thể không đổi đúng tỷ lệ.
- **Ghi chú** có tiêu đề, định dạng văn bản, chèn liên kết và đính kèm tệp. Chạm biểu tượng ảnh để chọn nhiều ảnh cùng lúc. Chạm kẹp giấy để chọn nhiều tệp. Ảnh nằm dưới nội dung theo lưới 2–5 cột tùy chiều rộng, mỗi trang tối đa ba hàng. Chạm để xem lớn, vuốt đổi ảnh, giữ để mở bằng ứng dụng ngoài. Dấu × gỡ ảnh khi nhấn **Lưu**. Giới hạn thực tế phụ thuộc bộ nhớ, dung lượng máy và ứng dụng chọn tệp.

### Tải xuống và bắt video

- Chọn **Tải xuống** trong menu. Chạm **Ảnh trên trang** để xem ảnh thu nhỏ, chọn từng ảnh hoặc tất cả. Giữ ảnh để mở trong tab mới. Có thể tốn thêm lưu lượng để hiển thị ảnh xem trước. **Tệp đã tải và đang tải** mở danh sách tác vụ.
- Chạm **Bắt video** hoặc **Quét lại video** sau khi trang đã phát. Danh sách dựa vào phần tử video, audio, đường dẫn media, siêu dữ liệu và yêu cầu WebView quan sát được. Thông số lấy từ trình phát, yêu cầu Range 1 KB cho dung lượng và danh sách HLS cho thời lượng. Cài đặt lọc giúp ẩn clip ngắn, nhẹ hoặc khung hình nhỏ. Chọn **Hiện cả clip ngắn** khi cần. Khi có từ hai tệp trực tiếp, có thể tải cả nhóm. HLS và DASH có quy trình chọn luồng và xuất riêng.
- **Tải nhanh liên kết** nhận URL HTTP(S) của tệp hoặc bài đăng trên Facebook, X, Instagram, VK và các trang khác. Cũng có thể dùng Chia sẻ của Android. Bài đăng mở trong tab rồi quét phương tiện, đôi khi cần đăng nhập và bấm phát. Danh sách chặn hỗ trợ URL cụ thể hoặc tên miền, mỗi dòng một mục. Tên miền áp dụng cả cho tên miền phụ.
- **Phát** dùng Media3 ExoPlayer cho MP4, HLS và DASH tương thích. Hỗ trợ chế độ toàn màn hình, phóng bằng hai ngón tay, tua khi nguồn cho phép, chỉnh sáng và âm lượng. PiP và phát nền phụ thuộc thiết bị, cài đặt hệ thống và quyền ứng dụng. Chọn hẹn giờ trước khi phát để tự dừng.
- **Cắt clip** nhập số giây, phút:giây hoặc giờ:phút:giây và lưu MP4 bằng Media3 Transformer. Giữ ứng dụng mở, bảo đảm bộ nhớ tạm còn chỗ. Cắt hoặc xuất DASH phù hợp với video có điểm kết thúc, nguồn trực tiếp không có DRM và codec tương thích. Kết quả tùy định dạng và thiết bị.
- **Tải HLS** cho phép chọn chất lượng rồi lưu phân đoạn MPEG-TS hiện có. Không ghi liên tục luồng Live. Bật **Chỉ tải qua Wi-Fi** để giới hạn kết nối tải. Với tác vụ đã bắt đầu, tệp tải hệ thống tuân theo điều kiện đã đặt lúc tạo, HLS và xuất clip kiểm tra lại khi mở yêu cầu mới. Mất Wi-Fi có thể làm tác vụ thất bại. Khi bật **Phụ đề HLS**, ứng dụng tìm phụ đề WebVTT tiếng Việt và Anh mà danh sách chính công bố và lưu thành tệp .vtt riêng. Phụ đề nhiều đoạn có thể lệch mốc thời gian.
- Chỉ tải nội dung bạn có quyền lưu. Không bảo đảm tải được mọi trang. DRM, đường dẫn blob nội bộ, mã truy cập hết hạn, định dạng không hỗ trợ, yêu cầu đăng nhập riêng hoặc máy chủ từ chối có thể khiến tải hoặc phát thất bại. Phát và xuất qua Media3 dùng kết nối trực tiếp, không mang cookie hồ sơ hoặc proxy riêng của ô.

### Trang chủ và thư viện

- Trên trang chủ, chạm chữ ký để sửa. Tạo thư mục rồi thêm lối tắt hoặc nhấn giữ lối tắt để sửa thư mục. Chọn **Sắp xếp** để kéo thả. Khi chọn **Thêm vào trang chủ** từ menu, ứng dụng điền tiêu đề và URL của trang đang mở.
- Mở **Bộ sưu tập** để lưu URL kèm tiêu đề, thư mục, thẻ và ghi chú. Nhập tên thư mục khi lưu. Nhập nhiều thẻ cách nhau bằng dấu phẩy. Lọc bằng tên thư mục hoặc tìm theo `#thẻ`. Chạm mục đã lưu để mở, sửa, chuyển hoặc xóa. Room lưu thông tin trang và liên kết. Nội dung trang web vẫn cần kết nối mạng.
### Gemini

Vào **Cài đặt → Gemini AI**, lấy khóa cá nhân tại [Google AI Studio](https://aistudio.google.com/apikey) và nhập vào ứng dụng. Mặc định dùng `gemini-flash-latest`. Có thể điền mã mô hình mà tài khoản của bạn hỗ trợ. Mức suy luận áp dụng cho dòng Gemini 2.5. Không dùng lại khóa của bản cũ. Hạn mức và phí phụ thuộc tài khoản Google.

Khi gửi câu hỏi về trang, văn bản, địa chỉ và tiêu đề trang có thể được gửi đến Google Gemini. Tránh gửi dữ liệu nhạy cảm. Hội thoại kết thúc khi đóng bảng trợ lý.

### Sao lưu và khôi phục

1. Vào **Sao lưu và khôi phục → Xuất sao lưu**. Chọn bộ nhớ trên máy hoặc Google Drive trong trình chọn tệp Android. Để hiện Drive, cần cài và đăng nhập ứng dụng Drive có hỗ trợ trình chọn tệp. Thao tác này là sao lưu theo yêu cầu, không tự đồng bộ.
2. Đặt mật khẩu riêng cho tệp `.nova`, ít nhất 8 ký tự. Cất mật khẩu ở nơi an toàn. Đợi thông báo hoàn tất và kiểm tra Drive đã tải tệp lên.
3. Khi cần, chọn **Khôi phục sao lưu**, chọn tệp và nhập mật khẩu. Khôi phục ghi đè dữ liệu tương ứng. Hãy sao lưu trạng thái hiện tại trước. Với tệp JSON gốc bản 1.0.0, để trống mật khẩu. Chỉ nhập tệp do bạn tạo và tin cậy.
4. Đảm bảo còn đủ chỗ cho tệp tạm cùng các tệp đính kèm đã giải nén. Đóng các tác vụ tải tệp đang chạy trước khi khôi phục. Sau khi khôi phục, cấp lại quyền cho các tiện ích cần thiết.

Tệp .nova dùng PBKDF2-HMAC-SHA256 với salt ngẫu nhiên và AES-256-GCM theo khối. Bao gồm các tùy chọn thông thường, lịch sử, dấu trang, trang chủ, cặp tab, tab thường khi bật khôi phục tab, tỷ lệ, thông tin từng website, bộ sưu tập, ghi chú và tệp đính kèm, bộ lọc, hồ sơ proxy gồm thông tin xác thực, tiện ích và danh sách tải xuống. Bản sao không chứa bản thân tệp đã tải xuống ngoài ứng dụng. Tệp JSON cũ có thể chứa thông tin proxy dạng rõ.

Khóa API, mã PIN, cài đặt khóa, tab ẩn danh, quyền tiện ích, cookie, mật khẩu web và bộ nhớ riêng của website không được chuyển bằng bản sao. Cài đè có cùng chữ ký giúp giữ hồ sơ WebView trên thiết bị. Dùng dịch vụ tự động điền của Android để giảm việc nhập lại mật khẩu. Từng website có thể yêu cầu đăng nhập lại hoặc xác thực nhiều bước.

### Tiện ích

Mở **Tiện ích mở rộng → Nhập tiện ích ZIP**. Chọn ZIP có `manifest.json` ở gốc, phiên bản manifest 2 hoặc 3, chứa `content_scripts` với `matches` và các tệp CSS hoặc JS. Sau khi cài, mở website tương thích, vào lại bảng tiện ích rồi cấp quyền cho từng địa chỉ gốc. Tắt quyền hoặc gỡ tiện ích trong cùng bảng. Tải lại các tab khác đang mở để thay đổi có hiệu lực.

Tiện ích chạy trong ngữ cảnh trang chính sau khi tải và có thể đọc, sửa nội dung website được cấp quyền. Chỉ dùng mã nguồn tin cậy. Không chạy trong tab ẩn danh. Giới hạn mỗi gói là 4 MiB sau giải nén và 256 tệp. Không hỗ trợ cài trực tiếp từ Chrome Web Store, CRX, API chrome.*, tiện ích nền, service worker hay toàn bộ tính năng của trình duyệt Chromium trên máy tính.

Ví dụ CSS đi kèm trong `examples/reading`. Để thử, nén trực tiếp hai tệp trong thư mục này thành ZIP, cài và bật trên một trang có đoạn văn.

## Kiểm tra mã hóa trên JDK 17

```bash
mkdir -p build/checks
javac -d build/checks app/src/main/java/com/leha/nova/data/BackupCipher.java checks/BackupTest.java
java -cp build/checks BackupTest
```

## Kiểm thử giao diện Android

Chạy `./gradlew testDebugUnitTest` để kiểm tra hồ sơ, tab, lịch sử, dấu trang, lưới ảnh, các chế độ menu, xử lý dữ liệu video và bố cục điện thoại, máy tính bảng bằng Robolectric cho Android 15. Ảnh kết quả nằm trong `app/build/snapshots/`. Nội dung WebView và bàn phím hệ thống không được hiển thị trong môi trường này.

## Kiểm tra trang chủ

Khi có Node.js, Playwright và Chromium, chạy `node checks/home.cjs` ở thư mục gốc. Đặt biến `CHROMIUM` nếu tệp thực thi nằm ngoài `/usr/bin/chromium`. Bài kiểm tra dùng dữ liệu mẫu và mô phỏng cầu nối Android ở năm chiều rộng.

## Ghi chú kỹ thuật

- Vị trí đầu tiên dùng proxy toàn cục của WebView. Các màn khác tải trang qua proxy riêng (yêu cầu GET); gửi biểu mẫu (POST) đi qua proxy của màn 1.
- Tách phiên mỗi màn cần Android System WebView bản mới (hỗ trợ multi-profile).
- Chạy `node checks/media.cjs` để kiểm tra quét video bằng dữ liệu mẫu. Không cần truy cập website bên ngoài.

## Cấu trúc mã nguồn

```
app/src/main/java/com/leha/nova/
  BrowserActivity.kt   màn hình chính
  browser/             tab, WebView client, phiên làm việc
  ui/                  thanh địa chỉ, chia màn, các bảng chọn
  proxy/               proxy và DNS qua HTTPS
  adblock/             bộ chặn quảng cáo
  media/               toàn màn hình, phát nền, tải xuống
  ai/                  trợ lý AI
  tools/               tìm trong trang, chế độ đọc, chụp màn hình, đọc to
  home/                trang chủ
  security/ settings/ data/ core/
app/src/main/assets/   trang chủ và các script trang
```

## Giấy phép

Copyright © 2026 Le Ha. Phát hành theo giấy phép Apache License 2.0 — xem `LICENSE`.
