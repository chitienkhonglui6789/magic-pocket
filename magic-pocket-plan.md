# MAGIC POCKET — Kế hoạch triển khai chi tiết (bản cho team)

| | |
|---|---|
| Sản phẩm | **Magic Pocket** — app Android sổ chi tiêu cá nhân, ghi nhanh, riêng tư, dùng offline |
| Phiên bản tài liệu | 1.0 (thay thế `plan.md` bản solo) |
| Đối tượng đọc | Product/UX, Designer, Android engineers, QA |
| Trạng thái | Sẵn sàng khởi động Sprint 0. Các điểm còn mở nằm ở mục 17 |

## Mục lục

1. Tổng quan sản phẩm
2. Nguyên tắc sản phẩm và trải nghiệm
3. Phạm vi và tiêu chí phát hành
4. Kịch bản người dùng chính
5. Đặc tả chức năng theo epic
6. Hệ thống thiết kế, chuyển động, xúc giác, giọng văn
7. Kiến trúc kỹ thuật
8. Mô hình dữ liệu và truy vấn
9. Đặc tả logic nghiệp vụ
10. Hợp đồng tích hợp (deeplink, thông báo, backup, CSV)
11. Chiến lược kiểm thử và chất lượng
12. Team, quy trình và cách dùng Antigravity
13. Lộ trình theo sprint
14. Rủi ro
15. Phát hành và vận hành
16. Số liệu và dogfood
17. Nhật ký quyết định và câu hỏi mở
18. Phụ lục

---

## 1. Tổng quan sản phẩm

### 1.1 Tầm nhìn

> Ghi một khoản chi nhanh đến mức không thấy phiền, và dễ chịu đến mức muốn quay lại ghi tiếp.

Magic Pocket là app một người dùng, một máy, không tài khoản, không đám mây. Dữ liệu ở trên điện thoại. Không quảng cáo.

### 1.2 Người dùng và công việc cần làm (JTBD)

- **Người dùng mục tiêu:** người đi làm hoặc sinh viên ở Việt Nam, chi tiêu bằng cả tiền mặt và chuyển khoản, muốn biết "tiền đi đâu" nhưng đã bỏ app sổ chi tiêu trước đây vì thấy phiền.
- **Công việc chính:** "Khi tôi vừa trả tiền xong, tôi muốn ghi lại trong vài giây để cuối tuần biết mình đã chi gì, mà không phải ép mình."
- **Công việc phụ:** ghi bù cuối ngày; biết còn bao nhiêu tiêu được mỗi ngày; tin rằng số dư trong app khớp tiền thật; không mất dữ liệu khi đổi máy.

### 1.3 Thước đo thành công

| Nhóm | Thước đo | Ngưỡng mục tiêu (v1) |
|---|---|---|
| Tốc độ | Khoản chi chuẩn: số chạm | ≤ 3 |
| Tốc độ | Khởi động nguội tới lúc gõ được | < 500 ms trên máy tham chiếu |
| Thói quen | Tỷ lệ ngày có ghi (gồm "không chi gì") trong 4 tuần dogfood | ≥ 80% mỗi người dùng thử |
| Chất lượng nhập | Khoản bị sửa trong 1 phút sau khi lưu | < 8% |
| Tin cậy | Lỗi mất dữ liệu | 0 |
| Ổn định | Phiên không crash trong dogfood | ≥ 99,5% |
| Cảm nhận | Tổng kết tuần "có ích" (khảo sát 1 câu) | ≥ 70% người dùng thử |

### 1.4 Bối cảnh cạnh tranh (khảo sát nhanh, cần cập nhật khi vào Sprint 0)

- Thị trường sổ chi tiêu rất đông, và nhiều app đặt tên có chữ "Pocket".
- Các hướng khác biệt thường gặp: tự động đọc SMS/thông báo ngân hàng, nhập bằng giọng nói, trợ lý AI, quét hóa đơn. Một số app tuyên bố thêm khoản chi dưới 5 giây. Một số app cũng nhấn mạnh ghi từ widget, dữ liệu chỉ lưu trên máy và hỗ trợ tiếng Việt.
- **Định vị của Magic Pocket:** không chạy đua số tính năng. Thắng bằng (1) độ hoàn thiện của vòng lặp ghi, (2) thiết kế thói quen tử tế (không phạt, không áp lực), (3) riêng tư tuyệt đối, (4) nhẹ.
- Tự động bắt thông báo ngân hàng là ma sát thấp nhất nhưng tốn công và rủi ro; để lại backlog (mục 3.3).

### 1.5 Tên và thương hiệu

- **Magic Pocket** gợi hình ảnh cái túi "bỏ vào là xong". Ẩn dụ này đi xuyên suốt sản phẩm: ví/tài khoản gọi là **"Túi"**; khoản vừa lưu hiện như vừa "rơi vào túi"; hiệu ứng lưu là con số trượt vào túi.
- **Cần kiểm tra trước khi cam kết tên** (việc của PO, hoàn thành trong Sprint 0):
  - Tra Google Play, App Store, tên miền, mạng xã hội, và cơ sở dữ liệu nhãn hiệu của Cục Sở hữu trí tuệ Việt Nam.
  - "Túi thần kì" là hình ảnh gắn với Doraemon. Tên "Magic Pocket" bản thân là cụm từ chung, nhưng **tuyệt đối không dùng** hình ảnh, màu chủ đạo (xanh dương/trắng, nửa vòng tròn ở bụng, chuông), nhân vật hay câu chữ của Doraemon trong icon, giao diện, store listing.
  - Theo hiểu biết của mình, "Magic Pocket" còn là tên một hệ thống hạ tầng lưu trữ của Dropbox (không phải app tiêu dùng); vẫn nên tra để chắc chắn không có xung đột.
- Giữ tên ở **một nơi duy nhất** trong code (`app_name`, `applicationId`, scheme deeplink) để đổi được nếu phải.
- Khẩu hiệu (chọn sau, nháp): "Ghi trong ba chạm." / "Bỏ vào túi, nhẹ như không."

---

## 2. Nguyên tắc sản phẩm và trải nghiệm

### 2.1 Nguyên tắc

| Nguyên tắc | Cụ thể |
|---|---|
| Ghi một khoản chi ≤ 3 chạm | số tiền, 1 chip danh mục, nút lưu; mọi thứ khác có mặc định |
| Mở app là nhập được ngay | màn nhập là màn đầu tiên, bàn phím sẵn, không màn chào |
| Không chặn người dùng | không hộp thoại xác nhận trong vòng lặp; sai thì Hoàn tác |
| Ghi nhanh, phân loại sau | không chọn danh mục vẫn lưu được ("Chưa phân loại") |
| Phản hồi tức thì và dễ chịu | lưu xong là thấy kết quả; xúc giác và chuyển động ngắn; không loading |
| Luôn hiện giá trị thật | gõ "25" hiện "= 25.000 ₫" |
| Số liệu đáng tin | luôn có "Điều chỉnh số dư" |
| Tha thứ, không phạt | quên ghi không mất gì; ghi bù là bình thường |
| Dữ liệu không mất | backup dễ thấy, restore an toàn |
| Gọn | ít màn, ít cài đặt, ít chữ |

### 2.2 Mô hình thói quen (Fogg: Động lực + Khả năng + Lời nhắc)

| Thành phần | Mục tiêu | Tính năng |
|---|---|---|
| Khả năng | Dễ đến mức không cần ý chí | màn nhập 3 chạm, bàn phím tự làm, mặc định thông minh, hoàn tác thay vì hỏi, ghi bù một chạm |
| Lời nhắc | Đúng lúc, không làm phiền | widget có trạng thái, shortcut, Quick Tile, nhắc cuối ngày thích ứng, tổng kết tuần |
| Động lực | Mỗi lần ghi để lại cảm giác tốt | khoảnh khắc lưu, "Không chi gì", lịch ngày đã ghi, tổng kết tuần, insight thật và hiếm |

Neo thói quen tốt nhất: **"vừa trả tiền xong"**. Đường nhanh nhất (widget, shortcut, tile) tối ưu cho khoảnh khắc đó. Ghi bù cuối ngày cũng là đường chính thức, phải nhanh không kém.

### 2.3 Guardrails (không vượt)

- Không chuỗi ngày bị reset, không huy hiệu/điểm/bảng xếp hạng.
- Không ngôn ngữ gây tội lỗi. Vượt ngân sách thì nói trung tính kèm bước tiếp theo.
- Tối đa **1 thông báo nhắc mỗi ngày** và **1 tổng kết mỗi tuần**; bị bỏ qua thì thưa dần rồi dừng, kèm một dòng giải thích trong app.
- Không âm thanh mặc định bật; không hiệu ứng ăn mừng quá đà; hiệu ứng không bao giờ chặn việc gõ tiếp.
- Không SDK analytics/quảng cáo/theo dõi. Không quyền INTERNET trong bản release.
- Thước đo "cuốn" là số ngày ghi đủ và cảm giác dễ chịu, không phải thời gian trong app.

### 2.4 Ngân sách trải nghiệm

| Hạng mục | Mục tiêu |
|---|---|
| Khởi động nguội → gõ được | < 500 ms (mốc Google; ấm < 200 ms, nóng < 150 ms) |
| Bấm "Lưu & tiếp" → sẵn sàng khoản kế | cảm giác tức thì, không rớt khung hình |
| Hiệu ứng lưu | 200-300 ms, không chặn gõ |
| Cuộn lịch sử | mượt với ≥ 5.000 giao dịch |
| Kích thước APK release | ≤ 12 MB |
| Vùng chạm | ≥ 48 dp |

"Máy tham chiếu": một máy tầm trung hiện hành và một máy cũ RAM 3-4 GB của team. Mọi mục tiêu đo trên cả hai.

---

## 3. Phạm vi và tiêu chí phát hành

### 3.1 Trong v1

1. Màn nhập nhanh với phản hồi sau khi lưu; "Không chi gì".
2. Lịch sử, sửa, xóa kèm Hoàn tác, tìm kiếm, lọc, phân loại nhanh.
3. Túi (ví/tài khoản), chuyển khoản giữa túi, điều chỉnh số dư.
4. Danh mục, ngân sách tháng, tổng quan, lịch ngày đã ghi, tổng kết tuần.
5. Lối tắt: App Shortcuts, widget 2 trạng thái, Quick Settings Tile.
6. Nhắc cuối ngày thích ứng; thông báo ngưỡng ngân sách.
7. Backup/restore JSON, export CSV, khóa app.
8. Dark mode, dynamic color, themed icon, tiếng Việt, accessibility.

### 3.2 Không làm trong v1

Đăng nhập, đồng bộ đám mây, backend, đa tiền tệ, quảng cáo, chuỗi ngày reset/huy hiệu/điểm, biểu đồ phức tạp, ngân sách theo từng danh mục, mục tiêu tiết kiệm, chia tiền nhóm, đính ảnh hóa đơn, OCR, analytics/crash SDK bên thứ ba, đa ngôn ngữ ngoài tiếng Việt, mã hóa cơ sở dữ liệu riêng.

### 3.3 Backlog sau v1 (chỉ làm khi dữ liệu dogfood cho thấy thiếu)

| Ý tưởng | Ghi chú |
|---|---|
| Bắt thông báo ngân hàng thành giao dịch "chờ duyệt" | giảm ma sát mạnh nhất; cần mẫu thông báo thật, quyền truy cập thông báo, tuyệt đối không dùng READ_SMS |
| Quét VietQR | điền sẵn số tiền, nội dung |
| Giao dịch định kỳ | tiền nhà, internet |
| Sổ nợ | |
| Ngân sách theo danh mục | |
| Nhập bằng giọng nói qua trợ lý | AppFunctions của Android còn sớm; chuẩn bị bằng điểm vào duy nhất `AddTransaction` |
| Mã hóa backup bằng mật khẩu | xem MP-1005 |
| Bản tiếng Anh | |

### 3.4 Tiêu chí phát hành v1 (Go/No-go ở cổng G2)

- Mọi story P0 xong và đạt tiêu chí chấp nhận; story P1 xong hoặc có quyết định hoãn bằng văn bản.
- 0 lỗi mất dữ liệu đang mở; 0 lỗi nghiêm trọng (crash khi lưu, số dư sai).
- Dogfood đạt các ngưỡng ở 1.3.
- Danh sách kiểm tra phát hành (mục 15.4) đạt 100%.
- Audit accessibility cơ bản đạt (mục 11.6).

---

## 4. Kịch bản người dùng chính

| ID | Kịch bản | Mong đợi |
|---|---|---|
| J1 | **Vừa trả tiền cà phê**, rút điện thoại, chạm widget "+ Chi" | màn nhập mở sẵn bàn phím → gõ `25` → chạm chip "Cà phê" → "Lưu & tiếp" → xong trong ~3 chạm |
| J2 | **Ghi bù cuối ngày** 6 khoản | ngày và túi giữ nguyên giữa các lần lưu; mỗi khoản 3 chạm; có "khoản vừa lưu" để sửa nhanh |
| J3 | **Hôm nay không chi gì** | chạm "Không chi gì" (ở màn nhập hoặc ngay trong thông báo nhắc) → ngày được tính là đã ghi, nhắc nhở im |
| J4 | **Nhập nhầm** 250 thay vì 25 | thấy ngay "= 250.000 ₫" và dòng "cao hơn thường lệ"; nếu đã lưu thì chạm ↶ hoàn tác hoặc chạm dòng để sửa |
| J5 | **Chủ nhật tối** xem tổng kết tuần | thẻ ngắn: chi tuần này so với tuần trước, ngày đã ghi 6/7, một insight, một hành động 30 giây |
| J6 | **Số dư lệch** vì quên ghi tiền mặt | vào túi → "Điều chỉnh số dư" → nhập số thực tế → xem chênh lệch → xác nhận |
| J7 | **Đổi điện thoại** | xuất backup ở máy cũ, restore ở máy mới, dữ liệu giống hệt; restore lỗi không làm mất dữ liệu hiện có |

---

## 5. Đặc tả chức năng theo epic

**Quy ước:** Ưu tiên P0 (bắt buộc), P1 (nên có), P2 (có thì tốt). Cỡ S (≤ 2 ngày), M (3-5 ngày), L (> 5 ngày) cho một kỹ sư. Sprint là đề xuất.

### E1. Nhập nhanh (Capture)

Bố cục màn nhập:

```text
┌──────────────────────────────┐
│ ↶ 25k Cà phê · Túi Tiền mặt ›│  "khoản vừa lưu" (mờ, chạm để sửa)
│  Chi    Thu    Chuyển     ⚙  │
│                              │
│            25   × nghìn      │  số tiền cực lớn + chip đơn vị
│          = 25.000 ₫          │  giá trị thật, luôn hiện
│                              │
│ [Cà phê★][Ăn uống][Đi lại][+]│  lưới CỐ ĐỊNH, ★ = gợi ý tô sáng
│ [Mua sắm][Hóa đơn][Khác]     │
│                              │
│ Hôm nay · Túi Tiền mặt · Ghi chú│ dòng thu gọn
│                              │
│  7   8   9    ⌫              │
│  4   5   6    +              │
│  1   2   3    −              │
│  tr  0   .   [ Lưu & tiếp ]  │  nút chính to nhất, sát ngón cái
└──────────────────────────────┘
 [ Nhập ]   [ Lịch sử ]   [ Tổng quan ]
```

| ID | Câu chuyện | P | Cỡ | Sprint | Tiêu chí chấp nhận |
|---|---|---|---|---|---|
| MP-101 | Là người dùng, tôi mở app và gõ số tiền ngay | P0 | L | S1 | Màn nhập là màn đầu; bàn phím tự làm (không dùng bàn phím hệ thống); số tiền hiển thị lớn; luôn có dòng "= X ₫" định dạng vi-VN; không có màn chào/onboarding |
| MP-102 | Nhập theo đơn vị nghìn hoặc đồng, cộng trừ | P0 | M | S1 | Mặc định nghìn: `25` → 25.000; chip "× nghìn/× đồng" đổi đơn vị và nhớ lựa chọn; phím góc trái dưới là **"tr"** (chế độ nghìn: `1.5` rồi `tr` = 1.500.000) hoặc **"000"** (chế độ đồng); `.` chỉ hoạt động ở chế độ nghìn; hỗ trợ `+` và `−`; giữ ⌫ để xóa hết; kết quả âm/0/quá lớn thì nút Lưu mờ kèm dòng báo ngắn; ví dụ chi tiết ở 9.1 |
| MP-103 | Chọn danh mục bằng một chạm trên lưới cố định | P0 | M | S1 | Lưới tối đa 8 chip + "+" mở danh sách đầy đủ; **vị trí chip không đổi khi đang gõ**; chạm chọn, chạm lại bỏ chọn; mỗi chip có chữ (không chỉ icon); chip có trạng thái chọn rõ ràng |
| MP-104 | Gợi ý danh mục thông minh | P1 | M | S2 | `CategorySuggester` (9.2) tô sáng tối đa 2 chip, không xếp lại lưới; bật/tắt được; có test độ chính xác top-3 trên bộ dữ liệu mẫu ≥ 80% (mục tiêu) |
| MP-105 | Ngày, Túi, Ghi chú gọn một dòng | P0 | M | S1 | Dòng "Hôm nay · Túi X · Ghi chú"; chạm "Hôm nay" hiện chip `Hôm nay/Hôm qua/Hôm kia/Chọn ngày`; chạm túi mở bottom sheet; chạm ghi chú mở ô nhập có gợi ý từ ghi chú cũ; **ngày và túi giữ nguyên giữa các lần Lưu & tiếp** |
| MP-106 | Lưu & tiếp / Lưu | P0 | M | S1 | Mọi lối đi qua `AddTransaction`; sau Lưu & tiếp: reset số tiền và ghi chú, giữ ngày/túi/tab; Lưu: lưu rồi sang Lịch sử; lỗi ghi DB: giữ nguyên dữ liệu nhập, hiện "Chưa lưu được" kèm Thử lại; không mất khoản vừa lưu nếu app bị kill ngay sau đó |
| MP-107 | Dòng "khoản vừa lưu" | P0 | M | S1 | Luôn ở trên ô số tiền, không che bàn phím/nút Lưu; hiện "25k Cà phê · Túi Tiền mặt" kèm ↶; chạm ↶ hoàn tác; chạm thân dòng mở sửa; khi chưa có khoản nào hôm nay hiển thị trạng thái "Hôm nay chưa ghi gì · Không chi gì" |
| MP-108 | Khoảnh khắc lưu | P1 | M | S2 | Xúc giác xác nhận bằng hằng số hệ thống; con số trượt vào dòng "khoản vừa lưu"; tổng "hôm nay" cuộn số; 200-300 ms; có thể gõ tiếp trong lúc hiệu ứng chạy; tôn trọng cài đặt rung và giảm chuyển động của hệ thống; âm thanh tùy chọn, mặc định tắt |
| MP-109 | "Không chi gì" | P0 | S | S1 | Chạm "Không chi gì" tạo `day_mark` cho hôm nay; dòng chuyển thành "Hôm nay không chi gì ↶"; ↶ hoàn tác; ngày được tính là đã ghi; nếu sau đó thêm giao dịch thì `day_mark` vẫn hợp lệ nhưng hiển thị ưu tiên giao dịch |
| MP-110 | Tab Thu và Chuyển | P0 | M | S2 | Thu: lưới danh mục thu; Chuyển: chọn túi nguồn và túi đích (khác nhau), không có danh mục; chuyển không tính vào thu/chi |
| MP-111 | Cảnh báo số bất thường | P2 | S | S5 | Khi ≥ 10 mẫu cùng danh mục và số nhập > max(3 × trung vị 20 khoản gần nhất, 500.000 ₫): hiện dòng nhỏ "cao hơn thường lệ", **không chặn** |
| MP-112 | Khôi phục bản nháp | P1 | S | S2 | Nếu app bị kill khi đang gõ, mở lại trong 10 phút thì khôi phục số tiền, tab, danh mục, ghi chú |
| MP-113 | Dòng phụ sau khi lưu | P1 | S | S4 | Khi có ngân sách: "Hôm nay đã chi 230k · còn 120k/ngày" vài giây; khi không có: chỉ "Hôm nay đã chi 230k"; giọng trung tính |
| MP-114 | Gợi ý lần đầu | P1 | S | S1 | Lần đầu mở: ô giữ chỗ "gõ 25 = 25.000 ₫"; tự mất sau khoản đầu tiên |
| MP-115 | Khởi động nhanh | P0 | M | S1, S6 | Application.onCreate gần như trống; DB mở nền ngay khi Activity khởi tạo; màn splash hệ thống giữ tới khi snapshot cài đặt đã sẵn (timeout an toàn 300 ms) để lưới chip không nhảy; Baseline Profile (S6) |

### E2. Lịch sử

| ID | Câu chuyện | P | Cỡ | Sprint | Tiêu chí chấp nhận |
|---|---|---|---|---|---|
| MP-201 | Xem giao dịch theo ngày | P0 | M | S2 | Nhóm theo ngày (hôm nay/hôm qua/dd/MM), tổng chi ngày; ngày có `day_mark` hiện "Không chi gì"; chip "Chưa phân loại (N)" khi có |
| MP-202 | Tìm kiếm và lọc | P1 | M | S2 | Tìm theo ghi chú và số tiền; lọc theo túi, danh mục, loại, khoảng thời gian; kết hợp được |
| MP-203 | Sửa giao dịch | P0 | M | S2 | Dùng lại UI màn nhập ở chế độ sửa; sửa xong số dư túi cập nhật ngay |
| MP-204 | Xóa kèm Hoàn tác | P0 | S | S2 | Vuốt để xóa; có Hoàn tác vài giây; hoàn tác chèn lại đúng bản ghi (cùng id, thời gian) |
| MP-205 | Lặp lại khoản này | P2 | S | S2 | Mở màn nhập điền sẵn từ khoản cũ, ngày hôm nay |
| MP-206 | Hiệu năng danh sách | P0 | S | S2 | Cuộn mượt với 5.000+ giao dịch giả; dùng khóa ổn định; truy vấn theo cửa sổ thời gian hoặc phân trang |

### E3. Phân loại nhanh

| ID | Câu chuyện | P | Cỡ | Sprint | Tiêu chí chấp nhận |
|---|---|---|---|---|---|
| MP-301 | Dọn các khoản chưa phân loại | P1 | M | S2 | Thẻ lần lượt từng khoản; 1 chạm chọn danh mục là sang thẻ kế; có Bỏ qua và Hoàn tác; hoàn thành 20 khoản trong dưới 1 phút (đo thủ công) |
| MP-302 | Áp dụng hàng loạt theo ghi chú | P2 | S | S5 | Khi ghi chú giống nhau (không phân biệt hoa thường/dấu) ≥ 3 khoản: đề nghị "Áp dụng cho N khoản" |

### E4. Túi và số dư

| ID | Câu chuyện | P | Cỡ | Sprint | Tiêu chí chấp nhận |
|---|---|---|---|---|---|
| MP-401 | Quản lý túi | P0 | M | S2, S5 | Thêm/sửa tên, loại (Tiền mặt, Ngân hàng, Ví điện tử, Thẻ, Khác), số dư khởi tạo; lưu trữ thay vì xóa nếu có giao dịch; kéo thả sắp xếp (S5); seed sẵn "Tiền mặt" |
| MP-402 | Số dư túi | P0 | S | S2 | Số dư tính bằng query (8.3), không lưu cứng; hiển thị ở chi tiết túi và bottom sheet chọn túi |
| MP-404 | Điều chỉnh số dư | P0 | M | S2 | Nhập "Số dư thực tế là X" → hiện chênh lệch (±) → xác nhận → tạo giao dịch ADJUSTMENT có dấu; ADJUSTMENT không tính vào thu/chi; có thể hoàn tác |
| MP-405 | Nhắc đối chiếu theo sự kiện | P2 | S | S4 | Xuất hiện trong tổng kết tuần khi (a) chưa có ADJUSTMENT nào trong 30 ngày hoặc (b) túi loại Tiền mặt có khoản chi lớn tuần này |

### E5. Danh mục

| ID | Câu chuyện | P | Cỡ | Sprint | Tiêu chí chấp nhận |
|---|---|---|---|---|---|
| MP-501 | Quản lý danh mục | P1 | M | S5 | Thêm/sửa tên, icon, màu; ẩn; kéo thả sắp xếp (quyết định thứ tự lưới); xóa danh mục có giao dịch thì bắt chọn danh mục thay thế; gộp hai danh mục |

### E6. Tổng quan và ngân sách

| ID | Câu chuyện | P | Cỡ | Sprint | Tiêu chí chấp nhận |
|---|---|---|---|---|---|
| MP-601 | Tổng quan tháng | P0 | M | S4 | Chọn tháng bằng mũi tên/vuốt; thẻ chi, thu, còn lại, so với tháng trước (% chỉ khi tháng trước > 0); chỉ tính INCOME và EXPENSE |
| MP-602 | Chi theo danh mục | P0 | M | S4 | Thanh ngang tự vẽ (không thư viện chart), sắp xếp giảm dần, "Chưa phân loại" hiển thị riêng; chạm mở danh sách khoản của danh mục; có nhãn chữ và mô tả cho TalkBack |
| MP-603 | Ngân sách tháng | P0 | M | S4 | Một con số ngân sách; thanh tiến độ; dòng "còn X, tức Y mỗi ngày" theo 9.4; vượt ngân sách: nói trung tính |
| MP-604 | Thông báo ngưỡng ngân sách | P1 | M | S4 | Báo khi vượt 80% và 100%, mỗi ngưỡng một lần mỗi tháng; sửa/xóa khoản làm giảm dưới ngưỡng thì cho phép báo lại; xin quyền thông báo đúng lúc |
| MP-605 | Insight bằng luật | P2 | M | S4 | Theo 9.5; tối đa 2; không lặp trong 14 ngày; chỉ khi đủ 14 ngày dữ liệu |

### E7. Ngày đã ghi và tổng kết tuần

| ID | Câu chuyện | P | Cỡ | Sprint | Tiêu chí chấp nhận |
|---|---|---|---|---|---|
| MP-701 | Lịch ngày đã ghi | P1 | M | S4 | Lưới ngày trong tháng; chấm đặc = có giao dịch hoặc `day_mark`; chấm rỗng = chưa ghi (màu trung tính, không đỏ); dòng "Đã ghi 21/25 ngày"; chạm ngày trống mở màn nhập với ngày đó điền sẵn; không bộ đếm chuỗi, không reset |
| MP-702 | Tổng kết tuần | P1 | L | S4 | Tính theo 9.6; thẻ mở lại được từ Tổng quan; thông báo tối Chủ nhật (giờ chỉnh được, mặc định 20:00); bỏ qua nếu tuần không có dữ liệu; tắt được; tự dừng nếu bỏ qua nhiều tuần liên tiếp |

### E8. Lối tắt ngoài app

| ID | Câu chuyện | P | Cỡ | Sprint | Tiêu chí chấp nhận |
|---|---|---|---|---|---|
| MP-801 | App Shortcuts | P0 | M | S3 | Tĩnh: "Thêm chi", "Thêm thu"; động: 3 danh mục dùng nhiều nhất (30 ngày), cập nhật có giới hạn tần suất; mở thẳng màn nhập qua deeplink (10.1) |
| MP-802 | Widget Glance 2 trạng thái | P0 | L | S3 | Chưa ghi hôm nay: "Hôm nay chưa ghi" + nút "+ Chi" nổi bật; đã ghi: "Hôm nay 230k" + nút "+"; không icon mặt mếu/giọng hối thúc; cập nhật sau mỗi lần lưu/xóa/Không chi; tự làm mới lúc 00:00; hỗ trợ dark mode/dynamic color; hiển thị đúng khi đang khóa app (không lộ số dư túi) |
| MP-803 | Quick Settings Tile | P1 | S | S3 | Bấm tile mở màn nhập; theo tài liệu Android hiện hành cho `targetSdk` (tra docs về cách mở Activity từ tile) |
| MP-804 | Gợi ý đặt widget | P2 | S | S3 | Sau khoản thứ 3 hiện một dòng có thể tắt ở Tổng quan; không dùng hộp thoại; không hiện lại sau khi đã tắt hoặc đã có widget |

### E9. Nhắc nhở

| ID | Câu chuyện | P | Cỡ | Sprint | Tiêu chí chấp nhận |
|---|---|---|---|---|---|
| MP-901 | Nhắc cuối ngày thích ứng | P0 | L | S3 | Theo máy trạng thái ở 9.7; mặc định 21:00; bỏ qua nếu hôm nay đã ghi hoặc "không chi"; nội dung "Hôm nay đã chi 230k. Còn khoản nào chưa ghi?"; hai nút **[Ghi nhanh]** và **[Không chi hôm nay]**; tối đa 1/ngày; thưa dần và tự dừng; đổi múi giờ/giờ hệ thống thì lập lịch lại |
| MP-902 | Xin quyền thông báo đúng lúc | P0 | S | S3 | Chỉ xin khi người dùng bật nhắc/ngưỡng ngân sách, kèm một câu giải thích; bị từ chối thì công tắc hiện trạng thái và dẫn tới cài đặt hệ thống |
| MP-903 | Gợi ý đổi giờ nhắc | P2 | S | S5 | Sau ≥ 14 ngày dữ liệu: đề xuất giờ = trung vị giờ ghi cuối ngày; chỉ đổi khi người dùng đồng ý |
| MP-904 | Hướng dẫn tối ưu pin | P1 | S | S3 | Màn Cài đặt có mục "Nhắc không hiện?" mở hướng dẫn cho các hãng phổ biến (Samsung, Xiaomi, Oppo/Realme, Vivo) |

### E10. Backup và export

| ID | Câu chuyện | P | Cỡ | Sprint | Tiêu chí chấp nhận |
|---|---|---|---|---|---|
| MP-1001 | Xuất backup | P0 | M | S5 | Định dạng ở 10.3; lưu qua Storage Access Framework; có checksum; màn xác nhận kèm cảnh báo "file chứa dữ liệu tài chính dạng chữ thường, hãy lưu nơi riêng tư" |
| MP-1002 | Restore an toàn | P0 | L | S5 | Quy trình ở 10.4; kiểm tra định dạng, phiên bản, checksum, toàn vẹn tham chiếu; hiện tóm tắt trước khi ghi đè; tự tạo bản an toàn trước; ghi trong một transaction (lỗi thì rollback, dữ liệu cũ nguyên vẹn) |
| MP-1003 | Export CSV | P1 | S | S5 | Cột ở 10.5; UTF-8 có BOM; mở đúng tiếng Việt trong Excel/Google Sheets; chọn khoảng thời gian |
| MP-1004 | Nhắc backup | P1 | S | S5 | Hiện "Lần backup gần nhất: ..." ở Cài đặt; nhắc nhẹ trong tổng kết tuần nếu > 30 ngày chưa backup và có ≥ 50 giao dịch mới |
| MP-1005 | Mã hóa backup bằng mật khẩu | P2 | M | S6/backlog | AES-GCM, khóa dẫn xuất bằng PBKDF2/Argon2, salt và nonce ngẫu nhiên; sai mật khẩu không làm hỏng dữ liệu; không lưu mật khẩu |

### E11. Khóa app

| ID | Câu chuyện | P | Cỡ | Sprint | Tiêu chí chấp nhận |
|---|---|---|---|---|---|
| MP-1101 | Khóa bằng sinh trắc/PIN | P1 | M | S5 | Mặc định tắt; bật thì khóa khi vào nền sau [30 giây] (chỉnh được); ẩn nội dung trong màn hình recents khi khóa bật; BiometricPrompt kèm PIN dự phòng |
| MP-1102 | Ghi nhanh khi đang khóa | P1 | S | S5 | Từ widget/shortcut/tile vẫn mở được màn nhập ở chế độ "chỉ thêm" (không thấy lịch sử, số dư, tổng quan) cho tới khi mở khóa |

### E12. Cài đặt và lần đầu

| ID | Câu chuyện | P | Cỡ | Sprint | Tiêu chí chấp nhận |
|---|---|---|---|---|---|
| MP-1201 | Màn cài đặt | P0 | S | tăng dần S1-S5 | Gồm: Túi, Danh mục, Ngân sách, Đơn vị mặc định, Nhắc (giờ), Tổng kết tuần, Âm thanh khi lưu, Khóa app, Backup/Restore, Export CSV, Về app |
| MP-1202 | Trải nghiệm lần đầu | P1 | S | S1 | Không onboarding; gợi ý tại chỗ (MP-114); ví "Tiền mặt" và danh mục mặc định có sẵn |
| MP-1206 | Nhật ký lỗi cục bộ | P2 | S | S6 | Màn ẩn trong Về app: xem/sao chép log lỗi (không chứa số tiền/ghi chú) để gửi thủ công cho team |

### E13. Nền tảng và chất lượng xuyên suốt

| ID | Câu chuyện | P | Cỡ | Sprint | Tiêu chí chấp nhận |
|---|---|---|---|---|---|
| MP-1301 | Accessibility | P0 | M | xuyên suốt, audit S6 | Theo 6.6 |
| MP-1302 | Giảm chuyển động và xúc giác theo hệ thống | P1 | S | S2 | Đọc hệ số tốc độ animation của hệ thống; bằng 0 thì bỏ chuyển động, giữ trạng thái cuối; xúc giác theo cài đặt hệ thống |
| MP-1303 | Giao diện hệ thống | P1 | S | S0, S6 | Dark mode, dynamic color, themed icon, edge-to-edge, cử chỉ quay lại |
| MP-1304 | Hiệu năng | P0 | M | S6 | Baseline Profile; Macrobenchmark khởi động nguội, lưu, cuộn; đạt ngân sách 2.4 |
| MP-1305 | Chuỗi văn bản | P0 | S | xuyên suốt | 100% chuỗi hiển thị trong `strings.xml`; không hardcode; lint chặn |

### Việc nền (Engineering enablers)

| ID | Việc | Sprint |
|---|---|---|
| EN-01 | Repo, Gradle (Kotlin DSL, version catalog), 3 module, build variants debug/release/benchmark | S0 |
| EN-02 | CI GitHub Actions (mục 11.7), kiểm tra manifest không có INTERNET | S0 |
| EN-03 | Design tokens, theme, component nền (AmountKeypad, MoneyText, CategoryChip, LastSavedLine) | S0-S1 |
| EN-04 | Hạ tầng test: fake repository, `TestClock`, Room in-memory, bộ dữ liệu mẫu (persona) | S0-S1 |
| EN-05 | Dự án Macrobenchmark + Baseline Profile | S1 (khung), S6 (đo) |
| EN-06 | Pipeline release có ký (mục 15) | S5 |
| EN-07 | Test kiến trúc: `domain` không import Android (đảm bảo bằng module JVM); feature package không import lẫn nhau | S0 |

---

## 6. Hệ thống thiết kế, chuyển động, xúc giác, giọng văn

### 6.1 Token và thành phần

- Material 3, dynamic color, có bảng màu dự phòng khi hệ thống không hỗ trợ. Màu nhấn thương hiệu (ánh vàng như đồng xu) do Designer chọn ở Sprint 0, dùng tiết chế.
- Typography: số tiền dùng chữ số cùng độ rộng (tabular figures) để không nhảy khi cuộn số; thang chữ có kích thước rất lớn cho ô nhập.
- Khoảng cách theo lưới 4 dp. Vùng chạm tối thiểu 48 dp; phím số và nút Lưu lớn hơn rõ rệt.
- Thành phần nền: `AmountKeypad`, `MoneyText`, `AmountDisplay`, `CategoryChip`, `LastSavedLine`, `PocketSheet`, `DateChips`, `EmptyState`, `WeekRecapCard`, `DayDotCalendar`.
- Hành động chính (Lưu & tiếp) là khối nổi nhất màn hình, nằm sát bàn phím trong tầm ngón cái, có nhãn chữ.

### 6.2 Chuyển động

| Chuyển động | Thời lượng | Quy tắc |
|---|---|---|
| Chữ số số tiền cuộn | ≤ 120 ms | không làm trễ nhận phím tiếp theo |
| Khoảnh khắc lưu (số trượt vào "túi") | 200-300 ms | đường cong giảm tốc; chạy song song với việc reset ô nhập |
| Hoàn tác | ≤ 200 ms | đảo ngược của hiệu ứng lưu, nhẹ hơn |
| Chuyển tab/màn | theo mặc định hệ thống | không tự chế animation dài |

Nguyên tắc: **mọi hiệu ứng đều bị ngắt được và không chặn nhập liệu**. Hệ số tốc độ animation của hệ thống bằng 0 thì bỏ hiệu ứng.

### 6.3 Xúc giác (haptics)

- Dùng các hằng số xúc giác có sẵn của hệ thống để nhất quán với các app khác; không tự chế rung đơn lẻ.
- Phím số: nhẹ (kiểu phím bàn phím). Nút Lưu: xác nhận rõ hơn một chút. Hoàn tác: nhẹ. Lỗi/không hợp lệ: ngắn.
- Nguyên tắc "ít mà tinh": rung quá nhiều gây khó chịu. Tôn trọng cài đặt rung của hệ thống. Có công tắc tắt xúc giác trong app nếu thấy cần (quyết định ở D-009).

### 6.4 Âm thanh

Tùy chọn "Âm thanh khi lưu", **mặc định tắt**. Một âm ngắn, dịu, không kéo dài.

### 6.5 Giọng văn và cách nói

- Ngắn, thân thiện, trung tính; không trách móc, không hối thúc; hạn chế dấu chấm than.
- Tốt: "Hôm nay đã chi 230k · còn 120k/ngày", "Tháng này ăn uống cao hơn tháng trước 18%.", "Đã tạm dừng nhắc."
- Tránh: "Bạn đã tiêu quá tay!", "Đừng quên ghi nhé!!", "Chuỗi của bạn sắp mất!"
- Vượt ngân sách: nêu số và một bước tiếp theo, không dùng màu đỏ báo động: "Còn 3 ngày, mỗi ngày khoảng 35k. Xem các khoản lớn?"
- Từ vựng thống nhất: **Túi** (ví/tài khoản), **khoản** (giao dịch), **Chưa phân loại**, **Không chi gì**, **Điều chỉnh số dư**, **Tổng kết tuần**.
- Định dạng tiền gọn: dưới 1.000 → "500₫"; 1.000-999.999 → "25k", "25,5k"; từ 1.000.000 → "1,5tr", "1,25tr" (dấu phẩy thập phân kiểu Việt Nam, bỏ số 0 thừa). Dạng đầy đủ luôn dùng dấu chấm ngăn nghìn: "25.000 ₫".
- Ngày: "Hôm nay", "Hôm qua", "Hôm kia", còn lại "dd/MM" (thêm năm nếu khác năm hiện tại).

### 6.6 Accessibility (tiêu chí audit ở S6)

- TalkBack đọc số tiền tự nhiên ("hai mươi lăm nghìn đồng"); phím số có nhãn; chip có trạng thái "đã chọn", "gợi ý".
- Dòng "khoản vừa lưu": đọc đầy đủ, có hành động tùy chỉnh "Hoàn tác" và "Sửa".
- Hỗ trợ cỡ chữ tới 200% mà không cắt chữ, không chồng chéo (chip xuống dòng, bàn phím giữ kích thước dễ bấm).
- Độ tương phản đạt chuẩn ở light và dark; màu không phải kênh thông tin duy nhất (thu/chi có dấu hoặc nhãn).
- Có thể thao tác bằng bàn phím ngoài/công tắc cơ bản ở các luồng chính.
- Thông báo và widget có mô tả nội dung rõ.

### 6.7 Nhận diện (hướng dẫn cho Designer)

- Icon app: hình túi tối giản kèm một tia sáng nhỏ; hỗ trợ themed icon. **Không** dùng nửa vòng tròn trắng trên nền xanh hay bất kỳ yếu tố nhận diện Doraemon.
- Thứ tự thiết kế ưu tiên: màn nhập (hoàn thiện cả trạng thái rỗng, đang gõ, đã lưu, lỗi, cỡ chữ lớn, dark) → widget → tổng kết tuần → phần còn lại.
- Designer giao prototype chuyển động của khoảnh khắc lưu **trước Sprint 1 một tuần** ("design runway").

---

## 7. Kiến trúc kỹ thuật

### 7.1 Module (3 module Gradle, gọn nhưng có ranh giới thật)

```text
:domain   Kotlin/JVM thuần. Model, interface repository, use case, logic thuần
          (AddTransaction, AmountParser, CategorySuggester, Insights, WeeklyRecap,
          ReminderPolicy, BalanceMath), Clock/TimeZone, Money, AppResult.
:data     Android library. Room, DAO, DataStore, repository implementation,
          backup/restore, CSV export, mapper.
:app      Android application. Compose UI, navigation, AppContainer (DI),
          widget/tile/shortcuts/reminder/notification entry points, manifest.
```

Phụ thuộc: `app → data, domain`; `data → domain`; `domain → (Kotlin stdlib, coroutines-core)`.

Lý do chọn: `domain` là module JVM nên **trình biên dịch chặn** mọi import Android (không cần tin vào review), test chạy trong vài giây, và hai kỹ sư có thể làm domain/data và UI song song. Không tách module theo feature vì app nhỏ; feature là **package** trong `:app` (`ui.entry`, `ui.history`, `ui.summary`, `ui.settings`...). Luật: package feature không import lẫn nhau; dùng chung qua `ui.components`, `ui.theme`, `ui.navigation`. Kiểm bằng test kiến trúc (EN-07). Khi app lớn hơn có thể tách tiếp bằng một ADR.

### 7.2 Tầng và luồng dữ liệu

- MVVM + luồng một chiều: mỗi màn có `UiState` (bất biến), `Event` (UI → ViewModel), `Effect` (một lần: điều hướng, snackbar).
- ViewModel giữ `StateFlow<UiState>`; Composable chỉ nhận state và đẩy event; không logic nghiệp vụ trong Composable.
- Repository interface ở `:domain`, implementation ở `:data`. Đọc trả `Flow`; ghi là `suspend` và trả `AppResult` (sealed). Không throw xuyên tầng.
- Use case chỉ tạo khi có logic nghiệp vụ thật. **`AddTransaction` là điểm vào duy nhất** để tạo giao dịch; màn nhập, widget, deeplink, tile, nhắc, và sau này giọng nói đều đi qua nó.
- Hoàn tác xóa: ViewModel giữ đối tượng đã xóa trong bộ nhớ; hoàn tác = chèn lại đúng id.

### 7.3 DI, điều hướng, luồng

- DI **thủ công**: `AppContainer` trong `Application`, các provider lazy; ViewModel factory đơn giản. Lý do: giảm thời gian build và khởi động. Xem lại bằng ADR nếu đồ thị phụ thuộc vượt ~30 provider.
- Navigation Compose với route type-safe (serializable). Điều hướng có tham số điền sẵn qua deeplink (10.1).
- Dispatchers và `Clock` được truyền vào qua constructor; không gọi `System.currentTimeMillis()` hoặc `Dispatchers.IO` cứng trong logic.
- Không `GlobalScope`, không `runBlocking` trong code production; bắt exception phải rethrow `CancellationException`.

### 7.4 Chiến lược khởi động (ngân sách < 500 ms)

1. `Application.onCreate` gần như trống; mọi thứ lazy.
2. `MainActivity.onCreate`: kích hoạt mở DB trên luồng nền (warm-up) ngay lập tức.
3. Dùng API Splash Screen của hệ thống (không animation tự chế), giữ cho tới khi snapshot cài đặt cần cho khung đầu (thứ tự lưới chip, đơn vị nhập, tab mặc định) đã đọc xong, với timeout an toàn 300 ms.
4. Khung đầu: bố cục màn nhập đầy đủ, bàn phím gõ được ngay; gợi ý và "khoản vừa lưu" nạp sau.
5. Người dùng cần ≥ 1 giây để gõ số nên DB đã sẵn khi bấm Lưu; nếu chưa, lưu xếp hàng đợi.
6. Baseline Profile cho đường khởi động và luồng lưu (S6).

### 7.5 Quyền, manifest, bảo mật và riêng tư

- Quyền chỉ gồm: `POST_NOTIFICATIONS` (xin khi bật nhắc), `USE_BIOMETRIC`, `VIBRATE`. **Không có INTERNET** trong bản release; CI kiểm tra manifest sau khi merge. Không `SCHEDULE_EXACT_ALARM` (dùng WorkManager).
- `allowBackup="false"` trong v1 (backup do người dùng chủ động bằng file; tránh dữ liệu tài chính lên đám mây ngoài ý muốn). Ghi vào D-006, có thể xem lại.
- Component exported: chỉ Activity nhận deeplink `magicpocket://`. Deeplink **chỉ điền sẵn màn nhập, không bao giờ tự lưu**; validate mọi tham số (10.1). Hành động thông báo dùng `PendingIntent` nội bộ, không exported.
- Không log số tiền, ghi chú, tên túi ở release (dùng một lớp `Logger` mỏng, release là no-op với dữ liệu nhạy cảm).
- Dữ liệu chỉ nằm trong bộ nhớ riêng của app. Màn recents ẩn nội dung khi khóa app bật.
- Cơ sở dữ liệu không mã hóa riêng (dựa vào mã hóa lưu trữ của hệ điều hành) — ghi nhận trong D-005.

### 7.6 Build và công cụ

- Gradle Kotlin DSL, version catalog; Room qua KSP; R8 + shrinkResources cho release.
- Build type: `debug` (applicationIdSuffix `.debug`, cài song song), `release`, `benchmark` (cho Macrobenchmark/Baseline Profile).
- minSdk 26; compileSdk/targetSdk theo bản ổn định mới nhất và yêu cầu hiện hành của Google Play. **Tra bản stable mới nhất từ nguồn chính thức** của mọi thư viện trước khi khai báo; không dùng số phiên bản nhớ từ trước.
- Format và phân tích tĩnh: Spotless (ktlint), Android Lint. Thêm công cụ khác cần ADR.
- Danh sách thư viện được phép: Compose + Material 3, Navigation Compose, Room, DataStore (Preferences), Coroutines, kotlinx.serialization (cho backup JSON), Glance, WorkManager, androidx.biometric, Splash Screen, Profile Installer; test: JUnit, Turbine, Robolectric (nếu cần), Macrobenchmark. Thư viện ngoài danh sách phải qua PR + ADR.

---

## 8. Mô hình dữ liệu và truy vấn

### 8.1 Bảng (Room)

**`pocket`**

| Cột | Kiểu | Ghi chú |
|---|---|---|
| id | INTEGER PK autoGenerate | |
| name | TEXT NOT NULL | |
| kind | TEXT NOT NULL | CASH, BANK, EWALLET, CARD, OTHER |
| initialBalance | INTEGER NOT NULL DEFAULT 0 | đồng |
| sortOrder | INTEGER NOT NULL | |
| isArchived | INTEGER NOT NULL DEFAULT 0 | |
| createdAt | INTEGER NOT NULL | epoch millis |

**`category`**

| Cột | Kiểu | Ghi chú |
|---|---|---|
| id | INTEGER PK autoGenerate | |
| name | TEXT NOT NULL | |
| iconKey | TEXT NOT NULL | khóa icon cố định |
| colorIndex | INTEGER NOT NULL | chỉ số vào bảng màu |
| kind | TEXT NOT NULL | EXPENSE, INCOME |
| sortOrder | INTEGER NOT NULL | quyết định thứ tự lưới chip |
| isHidden | INTEGER NOT NULL DEFAULT 0 | |
| createdAt | INTEGER NOT NULL | |

**`txn`** (tên `txn` để tránh từ khóa SQL `TRANSACTION`)

| Cột | Kiểu | Ghi chú |
|---|---|---|
| id | INTEGER PK autoGenerate | |
| type | TEXT NOT NULL | EXPENSE, INCOME, TRANSFER, ADJUSTMENT |
| amount | INTEGER NOT NULL | đồng; > 0 cho EXPENSE/INCOME/TRANSFER; **có dấu** cho ADJUSTMENT (≠ 0) |
| categoryId | INTEGER NULL | FK → category; null = Chưa phân loại; luôn null với TRANSFER/ADJUSTMENT |
| pocketId | INTEGER NOT NULL | FK → pocket (túi nguồn/túi bị tác động) |
| toPocketId | INTEGER NULL | FK → pocket; chỉ có với TRANSFER, khác pocketId |
| note | TEXT NULL | tối đa 200 ký tự |
| occurredAt | INTEGER NOT NULL | epoch millis (UTC) |
| createdAt | INTEGER NOT NULL | |
| updatedAt | INTEGER NOT NULL | |

**`day_mark`**

| Cột | Kiểu | Ghi chú |
|---|---|---|
| dateEpochDay | INTEGER PK | ngày theo múi giờ lúc tạo |
| kind | TEXT NOT NULL | NO_SPEND |
| createdAt | INTEGER NOT NULL | |

Chỉ mục: `txn(occurredAt)`, `txn(pocketId, occurredAt)`, `txn(categoryId, occurredAt)`, `txn(toPocketId)`.

Quy tắc toàn vẹn (kiểm ở domain và test DAO; có thể thêm ràng buộc CHECK bằng migration): TRANSFER có `toPocketId` và khác `pocketId`; các loại khác `toPocketId` null; không xóa danh mục/túi còn giao dịch mà không xử lý (ẩn/lưu trữ/chuyển).

Quyết định: id `Long` tự tăng; **xóa thật** (không soft delete); hoàn tác bằng chèn lại cùng id trong phiên; restore chèn kèm id gốc.

### 8.2 Cài đặt (DataStore Preferences)

`unit` (K | D), `monthlyBudget` (Long?), `reminderEnabled`, `reminderMinuteOfDay`, `reminderState` (consecutiveIgnored, pausedUntilEpochDay, stopped), `recapEnabled`, `recapMinuteOfDay`, `recapIgnoredCount`, `soundOnSave`, `hapticsEnabled`, `lockEnabled`, `lockTimeoutSec`, `lastBackupAt`, `chipOrderComputedAt`, `installedAt`, `savedEntryCount`, `widgetTipDismissed`, `budgetAlerted` (tháng → ngưỡng đã báo), `insightsShown` (loại → lần cuối), `draft` (biểu thức, tab, categoryId, note, timestamp).

### 8.3 Truy vấn then chốt

Số dư túi (không lưu cứng):

```sql
SELECT p.id,
       p.initialBalance
     + COALESCE((SELECT SUM(amount) FROM txn WHERE pocketId = p.id AND type = 'INCOME'), 0)
     - COALESCE((SELECT SUM(amount) FROM txn WHERE pocketId = p.id AND type = 'EXPENSE'), 0)
     - COALESCE((SELECT SUM(amount) FROM txn WHERE pocketId = p.id AND type = 'TRANSFER'), 0)
     + COALESCE((SELECT SUM(amount) FROM txn WHERE toPocketId = p.id AND type = 'TRANSFER'), 0)
     + COALESCE((SELECT SUM(amount) FROM txn WHERE pocketId = p.id AND type = 'ADJUSTMENT'), 0)
       AS balance
FROM pocket p;
```

Tổng thu/chi theo kỳ `[start, end)` (chỉ INCOME và EXPENSE):

```sql
SELECT type, SUM(amount) AS total
FROM txn
WHERE type IN ('INCOME', 'EXPENSE') AND occurredAt >= :start AND occurredAt < :end
GROUP BY type;
```

Chi theo danh mục (null = Chưa phân loại):

```sql
SELECT categoryId, SUM(amount) AS total, COUNT(*) AS cnt
FROM txn
WHERE type = 'EXPENSE' AND occurredAt >= :start AND occurredAt < :end
GROUP BY categoryId
ORDER BY total DESC;
```

Ngày đã ghi trong tháng = hợp của (các ngày có `txn`, tính theo múi giờ thiết bị) và `day_mark`. Việc đổi `occurredAt` → ngày địa phương làm ở tầng domain/data theo múi giờ được truyền vào, không dùng hàm ngày của SQLite phụ thuộc UTC.

### 8.4 Migration và seed

- `exportSchema = true`; file schema JSON được commit; mọi đổi schema phải tăng version, có `Migration`, có migration test (`MigrationTestHelper`); **cấm `fallbackToDestructiveMigration`**.
- Seed khi tạo DB lần đầu: một túi "Tiền mặt"; danh mục theo phụ lục 18.1.
- Backup chứa phiên bản schema; restore từ backup cũ phải nâng được lên schema mới (kiểm bằng test).

---

## 9. Đặc tả logic nghiệp vụ

### 9.1 AmountParser

Cú pháp: `biểu_thức := số (('+' | '−') số)*`, `số := chữ_số+ ['.' chữ_số{1,3}] ['tr']`.

Quy tắc:
- Chế độ **nghìn (K)**: giá trị số = n × 1.000 (làm tròn về đồng, half-up); số có hậu tố `tr` = n × 1.000.000. Tối đa 9 chữ số phần nguyên, 3 chữ số thập phân.
- Chế độ **đồng (D)**: số nguyên; phím `.` vô hiệu; phím `000` thêm ba chữ số 0; không có `tr`.
- Tính từ trái sang phải. Toán tử cuối chưa có số thì bỏ qua khi xem trước.
- Hợp lệ khi kết quả > 0 và ≤ 999.999.999.999 đồng. Âm, 0 hoặc vượt trần: không hợp lệ (Lưu bị vô hiệu, hiện dòng báo ngắn).

| Chế độ | Gõ | Giá trị |
|---|---|---|
| K | `25` | 25.000 |
| K | `1.5` | 1.500 |
| K | `0.5` | 500 |
| K | `50+30+20` | 100.000 |
| K | `1.5tr` | 1.500.000 |
| K | `25+` | 25.000 (xem trước) |
| K | `25−30` | không hợp lệ (âm) |
| D | `25000` | 25.000 |
| D | `25` rồi `000` | 25.000 |
| K | `0` | không hợp lệ |

### 9.2 CategorySuggester (v1)

Điểm cho mỗi danh mục chi (khi tab Chi) / thu (tab Thu):

`score = 0,30·tần_suất + 0,30·số_tiền + 0,20·giờ + 0,20·ghi_chú`, mỗi thành phần chuẩn hóa về [0,1].

- **tần_suất:** log(1 + số khoản 30 ngày gần nhất của danh mục) chuẩn hóa theo danh mục lớn nhất.
- **số_tiền:** tỷ lệ khoản trước đây của danh mục có số tiền trong ±5% số đang gõ (so trên đồng); 0 khi chưa có số.
- **giờ:** phân bố khoản theo khung giờ (sáng 5-11, trưa 11-14, chiều 14-18, tối 18-23, đêm 23-5) của danh mục, lấy giá trị ở khung giờ hiện tại.
- **ghi_chú:** khi có ghi chú: tỷ lệ token (đã bỏ dấu, hạ chữ thường) trùng với các ghi chú cũ của danh mục.
- Tô sáng tối đa 2 danh mục có `score ≥ 0,35` và cách danh mục thứ ba ≥ 0,05; ngược lại không tô sáng. Cần ≥ 20 giao dịch tổng mới bật.
- Trọng số và ngưỡng là hằng số cấu hình, tinh chỉnh bằng dữ liệu dogfood. Có bộ dữ liệu mẫu theo persona để test top-3 ≥ 80% (mục tiêu, không phải cam kết).
- **Thứ tự lưới chip** tách biệt với gợi ý: theo `sortOrder`; nếu người dùng chưa kéo sắp xếp tay, `sortOrder` được tính lại theo số khoản 30 ngày **mỗi thứ Hai 00:00 giờ địa phương** (hoặc khi mở Cài đặt → Danh mục và bấm "Sắp xếp theo mức dùng").

### 9.3 Quy tắc thời gian

- Lưu epoch millis (UTC). Ngày/tháng/tuần tính theo múi giờ hệ thống của thiết bị tại thời điểm tính.
- Tuần = thứ Hai tới Chủ nhật. Tháng = `[đầu tháng, đầu tháng sau)`.
- `occurredAt` khi tạo: nếu ngày chọn là hôm nay thì thời điểm hiện tại; nếu là ngày khác thì 12:00 giờ địa phương của ngày đó. Sửa giao dịch giữ nguyên giờ trừ khi đổi ngày.
- Đổi múi giờ/giờ hệ thống: tính lại "hôm nay", lập lại lịch nhắc/tổng kết/widget.

### 9.4 Ngân sách và "còn X mỗi ngày"

- Chi tháng = tổng EXPENSE trong tháng hiện tại.
- Số ngày còn lại `d` = số ngày từ hôm nay tới hết tháng (tính cả hôm nay). "Còn mỗi ngày" = `(ngân sách − chi tháng) / d`, làm tròn xuống tới nghìn.
- Nếu ngân sách − chi tháng ≤ 0: hiện "Đã vượt X" (trung tính), không hiện "còn mỗi ngày".
- Ngưỡng 80% và 100% so với ngân sách; lưu `budgetAlerted[tháng]` để chỉ báo một lần; sửa/xóa khoản làm tổng giảm dưới ngưỡng thì xóa đánh dấu tương ứng.

### 9.5 Insight bằng luật (tối đa 2, chỉ khi đủ ≥ 14 ngày dữ liệu)

| Mã | Điều kiện | Mẫu câu |
|---|---|---|
| I1 | Danh mục chi từ đầu tháng đến hôm nay cao hơn cùng kỳ tháng trước ≥ 30%, chênh ≥ 100.000 ₫, ≥ 5 khoản | "Cà phê tháng này 620k, nhiều hơn tháng trước 90k." |
| I2 | ≥ 4 tuần dữ liệu và một thứ trong tuần chiếm ≥ 25% tổng chi | "Bạn chi nhiều nhất vào thứ Bảy." |
| I3 | Có ≥ 5 khoản chưa phân loại | "Còn 7 khoản chưa phân loại · 40 giây là xong." |

Không hiện lại cùng một insight trong 14 ngày. Không bịa; mọi số lấy từ dữ liệu thật.

### 9.6 Tổng kết tuần

Tính cho tuần Hai-CN vừa kết thúc (hoặc tuần đang chạy nếu mở thủ công):
- `chiTuần`, `chiTuầnTrước`, `%` thay đổi (chỉ khi tuần trước > 0).
- `ngàyĐãGhi` (0-7): ngày có `txn` hoặc `day_mark`.
- `chưaPhânLoại`.
- Một insight đáng chú ý nhất (theo 9.5).
- **Một hành động** (ưu tiên): (1) phân loại N khoản nếu N ≥ 3; (2) nhắc đối chiếu số dư (MP-405); (3) nhắc backup (MP-1004).
- Nếu `ngàyĐãGhi = 0` và tuần trước cũng 0: không gửi thông báo.
- Thông báo: một dòng tóm tắt "Tuần này: chi 1,8tr (−8%) · ghi 6/7 ngày"; chạm mở thẻ tổng kết.
- Bỏ qua 3 tuần liên tiếp thì tự dừng và hiện một dòng trong app.

### 9.7 Máy trạng thái nhắc nhở cuối ngày

Trạng thái: `ACTIVE`, `PAUSED(until)`, `STOPPED`.

Mỗi ngày tại giờ nhắc `T`:
1. Nếu hôm nay có `txn` hoặc `day_mark` → **bỏ qua**.
2. Nếu `STOPPED` → không làm gì. Nếu `PAUSED` và chưa tới `until` → bỏ qua.
3. Ngược lại: gửi thông báo "Hôm nay đã chi {x}. Còn khoản nào chưa ghi?" (nếu chưa chi gì: "Hôm nay chưa ghi gì. Có khoản nào không?") với [Ghi nhanh] và [Không chi hôm nay]. Tăng `pendingIgnored`.
4. Khi người dùng ghi bất cứ thứ gì, chạm thông báo hay bấm nút: `consecutiveIgnored = 0`.
5. Cuối ngày (00:00), nếu thông báo của ngày đó không có phản hồi: `consecutiveIgnored += 1`.
6. `consecutiveIgnored = 2` → `PAUSED` 3 ngày; `consecutiveIgnored ≥ 7` (qua các lần tạm dừng) → `STOPPED`, và lần mở app kế tiếp hiện dòng "Mình đã tạm dừng nhắc. Bật lại ở Cài đặt."

Cài đặt kỹ thuật: WorkManager one-time work lập lịch lần kế; **không đảm bảo đúng từng phút** (Doze, tối ưu pin) và đó là chấp nhận được; không dùng exact alarm. Lập lại lịch khi khởi động máy (WorkManager tự giữ), khi đổi giờ/múi giờ, khi người dùng đổi giờ nhắc.

---

## 10. Hợp đồng tích hợp

### 10.1 Deeplink

Scheme `magicpocket://` (đặt ở một hằng số; đổi được nếu đổi tên).

`magicpocket://add?type=expense|income|transfer&amount=<đồng>&category=<id>&pocket=<id>&to=<id>&date=YYYY-MM-DD&note=<text>`

| Tham số | Quy tắc |
|---|---|
| type | không hợp lệ thì mặc định `expense` |
| amount | số nguyên đồng, 1 ≤ amount ≤ trần; sai thì bỏ qua (ô trống) |
| category, pocket, to | phải tồn tại và không bị ẩn/lưu trữ; sai thì bỏ qua |
| date | không quá hôm nay + 1 ngày; sai thì mặc định hôm nay |
| note | cắt còn 200 ký tự |
| tham số lạ | bỏ qua |

Quy tắc an toàn: deeplink **chỉ điền sẵn** màn nhập. Không bao giờ tự lưu. Hành động "Không chi hôm nay" trong thông báo đi bằng `PendingIntent` nội bộ tới một receiver không exported.

Các đích khác: `magicpocket://overview`, `magicpocket://recap` (mở thẻ tổng kết tuần), `magicpocket://categorize` (phân loại nhanh).

### 10.2 Thông báo

| Channel id | Tên hiển thị | Độ quan trọng | Dùng cho |
|---|---|---|---|
| `reminder_daily` | Nhắc ghi chi tiêu | mặc định | MP-901 |
| `recap_weekly` | Tổng kết tuần | thấp | MP-702 |
| `budget_alert` | Ngưỡng ngân sách | mặc định | MP-604 |

Mọi thông báo có thể tắt riêng từng loại trong Cài đặt và trong cài đặt hệ thống. Nội dung thông báo **không** chứa số dư túi; chỉ chứa số đã chi hôm nay/tuần này (người dùng có thể tắt hiển thị số trong thông báo khi bật khóa app).

### 10.3 Định dạng backup (JSON, phiên bản 1)

```json
{
  "format": "magicpocket-backup",
  "version": 1,
  "schemaVersion": 1,
  "createdAt": 1767225600000,
  "appVersion": "1.0.0",
  "checksum": "sha256:<hex của trường data đã chuẩn hóa>",
  "data": {
    "pockets": [
      { "id": 1, "name": "Tiền mặt", "kind": "CASH", "initialBalance": 0,
        "sortOrder": 0, "isArchived": false, "createdAt": 1767225600000 }
    ],
    "categories": [
      { "id": 1, "name": "Cà phê", "iconKey": "coffee", "colorIndex": 3,
        "kind": "EXPENSE", "sortOrder": 0, "isHidden": false, "createdAt": 1767225600000 }
    ],
    "transactions": [
      { "id": 1, "type": "EXPENSE", "amount": 25000, "categoryId": 1, "pocketId": 1,
        "toPocketId": null, "note": "cf sáng", "occurredAt": 1767240000000,
        "createdAt": 1767240001000, "updatedAt": 1767240001000 }
    ],
    "dayMarks": [ { "dateEpochDay": 20450, "kind": "NO_SPEND", "createdAt": 1767225600000 } ],
    "settings": { "unit": "K", "monthlyBudget": 6000000 }
  }
}
```

Quy tắc: tiền luôn là số nguyên đồng; không có số thực; thời gian là epoch millis; thêm trường mới ở phiên bản sau phải tương thích ngược (bỏ qua trường lạ, mặc định trường thiếu). Tên file gợi ý: `magicpocket-backup-YYYYMMDD-HHmm.json`.

### 10.4 Quy trình restore

1. Người dùng chọn file (Storage Access Framework).
2. Đọc và kiểm tra: `format`, `version` được hỗ trợ, `schemaVersion` ≤ phiên bản app hiện tại, `checksum`.
3. Kiểm tra toàn vẹn tham chiếu trên bộ nhớ (mọi `categoryId`/`pocketId`/`toPocketId` tồn tại; TRANSFER hợp lệ; số tiền hợp lệ).
4. Hiện tóm tắt: "Sẽ thay thế dữ liệu hiện tại bằng N khoản, M túi, K danh mục (sao lưu lúc ...)". Cần xác nhận rõ.
5. **Tạo bản an toàn** dữ liệu hiện tại vào thư mục riêng của app (`pre-restore-<ts>.json`).
6. Trong **một Room transaction**: xóa các bảng, chèn dữ liệu mới (kèm id gốc), áp dụng cài đặt. Lỗi bất kỳ → rollback, dữ liệu cũ nguyên vẹn.
7. Thành công: làm mới widget, lập lại lịch nhắc/tổng kết; giữ bản an toàn 7 ngày; báo kết quả.
8. File hỏng/sai phiên bản/sai checksum: báo lỗi dễ hiểu, không đụng dữ liệu hiện có.

### 10.5 Export CSV

Cột: `date` (yyyy-MM-dd), `time` (HH:mm), `type`, `amount_vnd` (số nguyên, thu dương/chi dương theo loại), `category`, `pocket`, `to_pocket`, `note`. Phân cách dấu phẩy, ngoặc kép khi cần, UTF-8 có BOM, kết thúc dòng CRLF. Giá trị bắt đầu bằng `=`, `+`, `-`, `@` trong `note` được thêm dấu nháy đơn phía trước để tránh chèn công thức khi mở bằng bảng tính.

---

## 11. Chiến lược kiểm thử và chất lượng

### 11.1 Tháp kiểm thử

- **Unit test JVM (`:domain`)**: nhiều, nhanh; là lưới an toàn chính.
- **Test dữ liệu (`:data`)**: Room in-memory, migration test, backup/restore.
- **Test ViewModel**: Turbine + fake repository + `TestClock`.
- **Test UI**: ít, chỉ luồng chính (nhập → lưu & tiếp; hoàn tác; Không chi gì).
- **Thủ công trên máy thật**: cảm giác bấm, xúc giác, chuyển động, widget/tile/nhắc (agent và CI không thay thế được).

### 11.2 Danh mục test bắt buộc (mỗi mục là một ticket kiểm thử, thuộc story tương ứng)

| Khu vực | Test bắt buộc |
|---|---|
| AmountParser | bảng ở 9.1; chuỗi rỗng; ký tự lạ; vượt trần; chế độ K/D; `tr`; toán tử cuối; âm; 0 |
| Số dư túi | thêm/sửa/xóa/chuyển/điều chỉnh luôn khớp; ADJUSTMENT âm và dương; chuyển khoản không đổi tổng của hai túi cộng lại |
| Thống kê | TRANSFER/ADJUSTMENT bị loại; "Chưa phân loại" riêng; ranh giới tháng 23:59:59; tháng 2 năm nhuận; múi giờ Asia/Ho_Chi_Minh; đổi múi giờ |
| Ngày đã ghi | ngày có `txn`; ngày có `day_mark`; ngày vừa có cả hai; qua nửa đêm |
| Tổng kết tuần | tuần bắt đầu thứ Hai; tuần không dữ liệu; tuần trước bằng 0 (không chia cho 0); chọn đúng hành động ưu tiên |
| Nhắc nhở | bỏ qua khi đã ghi/Không chi; tăng và reset `consecutiveIgnored`; tạm dừng 3 ngày; dừng hẳn; đổi múi giờ |
| Ngân sách | còn mỗi ngày với tháng 28/29/30/31 ngày; ngày cuối tháng; vượt; báo ngưỡng đúng một lần; sửa/xóa làm giảm dưới ngưỡng |
| Gợi ý | top-3 trên bộ persona; dưới 20 giao dịch thì không tô sáng; không đổi thứ tự lưới khi đang gõ |
| Deeplink | tham số hợp lệ/không hợp lệ/lạ; không tự lưu; id không tồn tại |
| Backup/restore | vòng đi-về giống hệt (so sánh toàn bộ bảng); file hỏng; sai checksum; sai phiên bản; lỗi giữa chừng → rollback; backup từ schema cũ → app mới |
| Migration | từng bước nâng version với dữ liệu mẫu (gồm TRANSFER, ADJUSTMENT, chưa phân loại) |
| Khởi động/lưu | Macrobenchmark: khởi động nguội, thời gian lưu, cuộn 5.000 khoản |

### 11.3 Ma trận thiết bị thủ công (mỗi release candidate)

Tối thiểu: 1 Pixel (hoặc gần thuần Android), 1 Samsung, 1 Xiaomi/Redmi, 1 Oppo/Realme hoặc Vivo, 1 máy RAM 3-4 GB; Android thấp nhất hỗ trợ và Android mới nhất. Kiểm: widget, tile, shortcut, nhắc (tối ưu pin), xoay màn hình, cỡ chữ lớn, dark mode, TalkBack.

### 11.4 Định nghĩa Sẵn sàng (DoR)

Story có: mô tả, tiêu chí chấp nhận kiểm chứng được, thiết kế (nếu có UI), phụ thuộc đã xong, cỡ ước lượng, danh sách test cần có.

### 11.5 Định nghĩa Hoàn thành (DoD)

- Mọi tiêu chí chấp nhận đạt; code đã review (ít nhất 1 người; **2 người với mã chạm tiền, thời gian, backup/restore, migration**).
- Test mới xanh; CI xanh; không giảm độ phủ `:domain`.
- Chuỗi văn bản trong `strings.xml`; accessibility cơ bản (nhãn, vùng chạm, cỡ chữ).
- Không log dữ liệu tài chính; manifest không đổi quyền ngoài ý muốn.
- Đã bấm thử trên máy thật với phần UI/cảm giác.
- Tài liệu/ADR cập nhật nếu có quyết định mới.

### 11.6 Audit accessibility (S6)

Chạy TalkBack qua các luồng J1-J7; kiểm cỡ chữ 200%; kiểm tương phản; kiểm vùng chạm; kiểm điều hướng bằng bàn phím; bộ quét tự động (công cụ kiểm tra accessibility của Android) cho từng màn. Mọi lỗi mức nghiêm trọng phải sửa trước G2.

### 11.7 CI (GitHub Actions, nhẹ)

Trên mỗi PR: `spotlessCheck`, Android Lint, unit test (`:domain`, `:data`, `:app`), `assembleDebug`, và **kiểm tra manifest đã merge của bản release không có `INTERNET`**. Cache Gradle. Test UI/benchmark chạy theo yêu cầu hoặc theo đêm trên thiết bị khi có. Nhánh `main` bảo vệ: cần CI xanh và review.

---

## 12. Team, quy trình và cách dùng Antigravity

### 12.1 Vai trò (đề xuất 5 người; gộp vai trò nếu team nhỏ hơn)

| Vai trò | Trách nhiệm chính |
|---|---|
| Product/UX Owner | phạm vi, ưu tiên backlog, tiêu chí chấp nhận, kiểm tra tên/thương hiệu, tổ chức dogfood, quyết định Go/No-go |
| Product Designer | prototype màn nhập và chuyển động, design system, widget, tổng kết tuần, review UI thực tế trên máy |
| Android Lead | kiến trúc, ADR, `:domain`/`:data`, backup/restore, review mã nhạy cảm, CI/release |
| Android Dev ×2 | UI Compose, widget/tile/shortcut/nhắc, tổng quan/lịch sử |
| QA (bán thời gian hoặc dev kiêm) | kế hoạch test, ma trận thiết bị, audit accessibility, kiểm tra thủ công mỗi RC |

### 12.2 Workstream và quyền sở hữu mã

| Workstream | Phạm vi | Sở hữu chính |
|---|---|---|
| WS-A Capture | `ui.entry`, `AmountKeypad`, khoảnh khắc lưu, gợi ý | Dev 1 + Designer |
| WS-B Core | `:domain`, `:data`, backup/restore, migration | Android Lead |
| WS-C Surfaces | widget, tile, shortcut, nhắc, thông báo | Dev 2 |
| WS-D Insights | `ui.history`, `ui.summary`, lịch ngày, tổng kết tuần | Dev 1/Dev 2 sau S2 |
| WS-E Quality | CI, benchmark, accessibility, ma trận thiết bị, release | QA + Lead |

Quy tắc xung đột: mỗi story ghi rõ module/package được chạm; một workstream không sửa mã của workstream khác nếu chưa trao đổi; thay đổi `:domain` công khai (interface, model) cần review của Lead.

### 12.3 Quy trình

- **Nhịp:** sprint 2 tuần (S0 có thể 1 tuần). Họp ngắn hằng ngày, planning đầu sprint, review + retro cuối sprint. Designer chạy trước dev một sprint.
- **Nhánh:** trunk-based, nhánh ngắn `feat/MP-101-...`, `fix/...`; PR nhỏ (lý tưởng < 400 dòng thay đổi); squash merge; Conventional Commits.
- **PR:** mô tả, liên kết story, cách kiểm thử (lệnh + thao tác tay), ảnh/quay màn hình cho UI, ghi rõ phần chạm tiền/thời gian/backup.
- **ADR:** quyết định kiến trúc/công cụ ghi ở `docs/adr/NNNN-tieu-de.md` (bối cảnh, phương án, quyết định, hệ quả, tối đa 1 trang). ADR đầu tiên: 3 module + DI thủ công + không SDK bên thứ ba.
- **Kênh trao đổi:** một kênh chung cho team; lỗi/ý tưởng đều thành ticket; dogfood feedback có nhãn riêng.

### 12.4 Dùng Antigravity (agent) trong team

- Mỗi người mở conversation **mới cho mỗi story**, chế độ **Planning**; story P0 hoặc cỡ L dùng Artifact Review Policy **Request Review**, story nhỏ dùng **Agent Decides**. Không dùng Always Proceed. Fast chỉ cho sửa nhỏ.
- Prompt giao việc: dán ID story + đính kèm `@magic-pocket-plan.md` (mục liên quan) và nói rõ module/package được chạm.
- Người duyệt **đọc Implementation Plan** theo checklist: có phạm vi và "không làm"; file đúng module; không thêm thư viện ngoài danh sách; **tiêu chí kiểm thử cụ thể** (từng test, từng case biên) chứ không chỉ "viết unit test"; rủi ro và phần cần tự kiểm trên máy thật.
- Mã do agent viết vẫn theo DoD. **Con người phải đọc kỹ mã chạm tiền, thời gian, migration, backup/restore.**
- Terminal ở chế độ yêu cầu xác nhận; chặn lệnh nguy hiểm (`rm -rf`, `git push --force`, `git reset --hard`).
- Không hai agent cùng sửa một module/package; mỗi conversation một nhánh.
- Khi phải sửa agent cùng một lỗi lặp lại, đưa vào `AGENTS.md` hoặc rule thay vì nhắc lại bằng tay.

### 12.5 `AGENTS.md` (đặt ở thư mục gốc; không cần frontmatter, luôn được nạp; giữ ngắn)

```markdown
# Magic Pocket — sổ chi tiêu cá nhân (Android, offline, riêng tư)

Trả lời bằng tiếng Việt. Code và commit message bằng tiếng Anh. Chuỗi hiển thị nằm trong strings.xml.
Nguồn sự thật: @magic-pocket-plan.md. Không làm ngoài story được giao nếu chưa hỏi.

## Nguyên tắc trải nghiệm
- Vòng lặp "nhập -> lưu -> nhập tiếp" quan trọng hơn mọi tính năng khác. Không thêm hộp thoại xác nhận,
  màn trung gian hay thao tác nặng vào vòng lặp đó.
- Hiệu ứng và xúc giác không được chặn việc gõ tiếp. Tôn trọng cài đặt giảm chuyển động và rung của hệ thống.
  Xúc giác dùng hằng số có sẵn của hệ thống, tiết chế. Âm thanh mặc định tắt.
- Lưới chip danh mục giữ vị trí cố định khi đang gõ; gợi ý chỉ tô sáng.
- Không streak bị reset, không huy hiệu/điểm, không câu chữ gây tội lỗi.
  Tối đa 1 thông báo nhắc mỗi ngày và 1 tổng kết mỗi tuần; bị bỏ qua thì thưa dần rồi dừng.
- Mọi lối thêm giao dịch đi qua AddTransaction. Deeplink chỉ điền sẵn, không bao giờ tự lưu.

## Kiến trúc
- 3 module: :domain (Kotlin/JVM thuần), :data (Room, DataStore, backup), :app (Compose, DI thủ công, widget...).
- Feature là package trong :app, không import lẫn nhau. MVVM + UiState/Event/Effect.
- Không Hilt. Không thư viện ngoài danh sách trong plan khi chưa hỏi. Không SDK analytics/quảng cáo. Không quyền INTERNET.

## Bất biến
- Tiền là Long (đồng), qua Money. Không Float/Double cho tiền.
- Thời gian lưu epoch millis; tính ngày/tuần/tháng theo múi giờ hệ thống; truyền Clock vào logic để test.
- Số dư túi tính bằng query, không lưu cứng. TRANSFER và ADJUSTMENT không tính vào thu/chi.
- Một ngày "đã ghi" nếu có giao dịch hoặc day_mark.
- Room: exportSchema = true, mọi đổi schema có Migration + migration test; không fallbackToDestructiveMigration.
- Không log số tiền, ghi chú, tên túi ở release.
- Tra bản stable mới nhất của thư viện từ nguồn chính thức trước khi khai báo version.

## Cách làm việc
- Implementation Plan phải có: phạm vi và việc KHÔNG làm; file tạo/sửa theo module; quyết định thiết kế kèm
  phương án thay thế; tiêu chí kiểm thử CỤ THỂ (từng test, từng case biên, kết quả mong đợi); rủi ro.
- Chỉ làm đúng story được giao. Task List chia bước nhỏ, mỗi bước build được.
- Xong thì chạy: spotlessCheck, lint, testDebugUnitTest, assembleDebug và báo kết quả thật.
  Test đỏ thì sửa code, không sửa test cho khớp.
- Phần không tự kiểm được (máy thật, cảm giác bấm, xúc giác, widget, TalkBack) phải nói rõ là việc con người kiểm.
- Walkthrough cuối: từng tiêu chí chấp nhận đạt hay chưa, kèm bằng chứng (lệnh đã chạy, kết quả).
- Commit nhỏ, Conventional Commits, chỉ khi build và test xanh.
- Nếu yêu cầu mâu thuẫn với file này hoặc plan, dừng lại và hỏi.
```

---

## 13. Lộ trình theo sprint

Ước lượng thô, tính lại sau Sprint 1 theo tốc độ thực tế của team. "Cổng" (gate) là điểm dừng để quyết định.

| Sprint | Mục tiêu | Story chính | Đầu ra / Tiêu chí thoát |
|---|---|---|---|
| **S0** (1 tuần) Nền móng | Repo, CI, 3 module, design token; kiểm tra tên; prototype màn nhập | EN-01, EN-02, EN-03 (khung), EN-04, EN-07, MP-1303 (khung) | App rỗng cài được, mở vào tab Nhập; CI xanh và chặn INTERNET; Designer giao prototype màn nhập + chuyển động lưu; ADR-0001; báo cáo kiểm tra tên |
| **S1** Vòng lặp nhập | Ghi được một khoản chi thật, nhanh | MP-101, 102, 103, 105, 106, 107, 109, 114, 115 (một phần), 1202; EN-05 (khung); seed DB | Ghi 10 khoản liên tiếp ≤ 3 chạm, hoàn tác chạy, "Không chi gì" chạy; test `AmountParser` đầy đủ; bấm thử trên máy thật |
| **S2** Lịch sử và túi | Dữ liệu xem/sửa được, số dư đúng | MP-104, 108, 110, 112, 201-206, 301, 401 (cơ bản), 402, 404, 1302 | Sửa/xóa/hoàn tác đúng; số dư luôn khớp; cuộn mượt 5.000 khoản; chuyển khoản và điều chỉnh số dư chạy |
| **S3** Lối tắt và nhắc | Giải quyết chuyện "quên ghi" | MP-801, 802, 803, 804, 901, 902, 904 | Từ màn hình chính ghi một khoản ≤ 3 chạm; widget 2 trạng thái; nhắc thích ứng đúng máy trạng thái; **bắt đầu dogfood (DF1)**; **Cổng G1 (chuẩn bị)** |
| **S4** Tổng quan và thói quen | Nhìn lại và giữ nhịp | MP-113, 601-605, 701, 702, 405 | Số liệu khớp tổng tay trên dữ liệu mẫu; lịch ngày đã ghi; tổng kết tuần chạy; DF1 chạy song song |
| **G1** (cuối S4) | **Cổng dogfood** | | Xem số liệu mục 16 sau tối thiểu 2 tuần dùng thật. Kết luận: giữ/đổi phạm vi S5-S6, đổi giọng văn, đổi gợi ý, hoặc đưa mục backlog lên |
| **S5** Tin cậy | Không bao giờ mất dữ liệu | MP-401 (đầy đủ), 501, 302, 903, 111, 1001-1004, 1101, 1102, 1201; EN-06 | Backup → restore sang máy khác giống hệt; mọi case lỗi an toàn; khóa app + ghi nhanh; pipeline release có ký |
| **S6** Mài và chuẩn bị phát hành | Cảm giác tinh tế, đo đạc, audit | MP-1301 (audit), 1304, 1305, 1303, 1005 (nếu còn chỗ), 1206; tinh chỉnh khoảnh khắc lưu, câu chữ | Đạt ngân sách 2.4 (khởi động, APK); audit accessibility đạt; ma trận thiết bị đạt; RC1 |
| **S7** Ổn định (đệm) | Sửa lỗi từ RC, dogfood vòng 2 | Bug, polish, tài liệu | **Cổng G2**: Go/No-go theo 3.4 |

Phụ thuộc quan trọng: MP-101..107 → 108, 110, 201 (cần `AddTransaction` và schema); MP-402 → 404 và 601; MP-802/901 cần `day_mark` (MP-109); MP-702 cần 601 và 701; MP-1002 cần schema ổn định (khóa schema trước S5).

---

## 14. Rủi ro

| # | Rủi ro | Mức | Giảm thiểu |
|---|---|---|---|
| R1 | Tên "Magic Pocket" xung đột nhãn hiệu/store, hoặc gây liên tưởng Doraemon | Cao | Kiểm tra ở S0; tên gom một chỗ để đổi; tuyệt đối không dùng nhận diện Doraemon; phương án dự phòng tên |
| R2 | Nhầm đơn vị nghìn/đồng gây sai số liệu im lặng | Cao | Dòng "= X ₫" luôn hiện lớn; cảnh báo số bất thường; theo dõi tỷ lệ sửa sau khi lưu; có thể chuyển mặc định sang đồng nếu dogfood cho thấy nhầm |
| R3 | Nhắc nhở không hiện trên một số hãng máy (tối ưu pin) | Cao | WorkManager; MP-904 hướng dẫn; ma trận thiết bị; không hứa đúng từng phút |
| R4 | Lỗi restore làm mất dữ liệu | Rất cao | Bản an toàn trước khi ghi; một transaction; kiểm tra checksum/tham chiếu; 2 người review; test rollback |
| R5 | Lỗi múi giờ/ranh giới tuần-tháng | Cao | `Clock`/`TimeZone` truyền vào; bộ test ranh giới; review kép |
| R6 | Widget Glance cập nhật chậm/lệch theo hãng máy | Trung bình | Cập nhật chủ động sau mỗi ghi + làm mới 00:00; test thủ công theo ma trận; thiết kế trạng thái chịu được dữ liệu cũ vài phút |
| R7 | Hiệu ứng làm chậm vòng lặp | Trung bình | Quy tắc "không chặn nhập"; Macrobenchmark; dogfood; có công tắc giảm hiệu ứng |
| R8 | Phạm vi phình (bắt thông báo ngân hàng, AI, đồng bộ) | Cao | Backlog 3.3; chỉ đưa lên sau G1 bằng bằng chứng; mọi thay đổi phạm vi qua Product Owner |
| R9 | Mã do agent sinh ra sai ở phần nhạy cảm | Cao | DoD: review kép; yêu cầu tiêu chí test cụ thể trong plan; con người đọc kỹ mã tiền/thời gian/backup |
| R10 | Thay đổi API nền tảng (tile, widget, thông báo) theo bản Android | Trung bình | Tra tài liệu hiện hành theo targetSdk; test trên Android mới nhất; không phụ thuộc hành vi không có tài liệu |
| R11 | Insight/tổng kết tuần gây cảm giác bị phán xét | Trung bình | Quy tắc giọng văn 6.5; khảo sát cảm giác ở G1; tắt được |
| R12 | Nợ accessibility dồn về cuối | Trung bình | Làm xuyên suốt, DoD có mục accessibility; audit ở S6 |
| R13 | Thị trường đông, khó khác biệt | Thấp-Trung bình | Định vị theo độ hoàn thiện vòng lặp ghi + riêng tư + thói quen tử tế; không chạy đua tính năng |

---

## 15. Phát hành và vận hành

### 15.1 Phiên bản và kênh

- Phiên bản `MAJOR.MINOR.PATCH`; `versionCode` tăng đơn điệu, sinh từ tag `vX.Y.Z` ở CI.
- Kênh v1: **APK/AAB ký** phát hành qua GitHub Releases hoặc kênh nội bộ của team; kênh thử nghiệm của cửa hàng là tùy chọn (D-008). Nếu lên Google Play: dùng kênh thử nghiệm nội bộ trước, rồi mới phát hành từng phần; tự kiểm tra các yêu cầu hiện hành của Play (mức API mục tiêu, Data Safety, chính sách).

### 15.2 Ký và bí mật

Keystore **không bao giờ vào git**; mật khẩu và khóa nằm trong secrets của CI; có ít nhất hai bản sao keystore lưu ở hai nơi an toàn do Lead quản lý. Mất keystore là mất khả năng cập nhật app.

### 15.3 An toàn khi cập nhật

- Mọi bản phát hành có migration test từ **tất cả** phiên bản schema đã phát hành.
- Trước khi phát hành một bản có đổi schema: nhắc người dùng backup (dòng nhẹ trong Cài đặt).
- Rollback: giữ các bản APK trước; nếu bản mới lỗi nghiêm trọng, phát bản vá thay vì kêu gỡ cài (gỡ cài là mất dữ liệu).

### 15.4 Danh sách kiểm tra phát hành

- [ ] Ghi một khoản chi ≤ 3 chạm, đo trên máy thật
- [ ] Mở app là vào thẳng màn nhập; widget, shortcut, tile hoạt động
- [ ] Điều chỉnh số dư đúng; thống kê không bị TRANSFER/ADJUSTMENT làm sai
- [ ] Backup → restore chéo máy giống hệt; file hỏng/sai checksum không mất dữ liệu
- [ ] Khóa app hoạt động và không cản ghi nhanh
- [ ] Nhắc và tổng kết tuần đúng quy tắc (bỏ qua khi đã ghi; thưa dần; tự dừng)
- [ ] Không còn chuỗi hardcode; không có quyền thừa; merged manifest không có INTERNET
- [ ] Không log dữ liệu tài chính; release build qua R8 không hỏng Room/serialization
- [ ] TalkBack, cỡ chữ 200%, dark mode, giảm chuyển động đạt
- [ ] Migration test xanh từ mọi schema đã phát hành
- [ ] Đạt ngân sách trải nghiệm 2.4 trên cả hai máy tham chiếu
- [ ] Đã kiểm tra tên/nhãn hiệu; icon và store listing không có nhận diện Doraemon
- [ ] Privacy Policy ngắn (không thu thập dữ liệu, không gửi dữ liệu đi) và mô tả quyền nếu lên cửa hàng

### 15.5 Hỗ trợ

Màn "Về app" có phiên bản, nút sao chép nhật ký lỗi cục bộ (không chứa số tiền/ghi chú) và liên hệ team. Không thu thập từ xa.

---

## 16. Số liệu và dogfood

### 16.1 Dogfood

- DF1: bắt đầu cuối S3, tối thiểu 2 tuần trước G1; mọi thành viên team dùng chi tiêu thật. DF2: trong S7 trên RC.
- Build debug có **màn thống kê cục bộ** (không gửi đi đâu, không có trong release): số ngày có ghi, số khoản mỗi ngày, % chưa phân loại, % khoản sửa trong 1 phút sau khi lưu, số lần Hoàn tác, số khoản ghi từ widget/shortcut/tile so với mở app, thời gian từ mở app đến lưu.
- Nhật ký thủ công hằng ngày: hôm nay có quên ghi không? Vì sao? (không có lời nhắc đúng lúc / lười / chán / không có điện thoại).
- Khảo sát 1 câu mỗi tuần: tổng kết tuần "có ích" hay "bị phán xét"?

### 16.2 Câu hỏi quyết định ở G1

1. Tỷ lệ ngày có ghi ≥ 80% chưa? Nếu chưa, vấn đề nằm ở lời nhắc, độ dễ hay phần thưởng?
2. Tỷ lệ sửa sau khi lưu có cao do nhầm đơn vị không (xem R2)?
3. Đường nào được dùng nhiều nhất: widget, shortcut, tile hay mở app? Đầu tư tiếp vào đường đó.
4. Gợi ý danh mục có đủ chính xác không? Phím "tr" có hữu ích hay gây rối?
5. Tổng kết tuần và insight có đáng giữ không?
6. Có đủ lý do đưa mục nào từ backlog 3.3 lên không?

---

## 17. Nhật ký quyết định và câu hỏi mở

### 17.1 Quyết định đã chốt (đổi bằng ADR)

| ID | Quyết định | Lý do |
|---|---|---|
| D-001 | 3 module Gradle (`:domain` JVM, `:data`, `:app`) | Ranh giới có trình biên dịch bảo vệ; test nhanh; team làm song song; không tách theo feature vì app nhỏ |
| D-002 | DI thủ công, không Hilt | Giảm build/khởi động; đồ thị nhỏ |
| D-003 | id `Long`, xóa thật, hoàn tác bằng chèn lại | Gọn; không có đồng bộ nên không cần UUID/soft delete |
| D-004 | Không SDK analytics/crash/quảng cáo, không quyền INTERNET | Riêng tư là giá trị cốt lõi; log lỗi cục bộ gửi thủ công |
| D-005 | Không mã hóa DB riêng (SQLCipher) | Dựa vào mã hóa lưu trữ của hệ điều hành; giảm độ phức tạp và kích thước; xem lại nếu có yêu cầu bảo mật cao hơn |
| D-006 | `allowBackup=false`, backup do người dùng xuất file | Tránh dữ liệu tài chính lên đám mây ngoài ý muốn; xem lại sau G1 |
| D-007 | Lưới chip cố định, gợi ý chỉ tô sáng | Trí nhớ cơ bắp; tránh bấm nhầm khi vị trí đổi |
| D-008 | Kênh phát hành v1: APK/AAB ký, Play là tùy chọn | Phù hợp app cá nhân; giảm gánh nặng chính sách ban đầu |
| D-009 | Xúc giác theo hằng số hệ thống; công tắc tắt xúc giác trong app: **chưa chốt** (mặc định theo hệ thống) | Quyết định sau khi dogfood |
| D-010 | Ví/tài khoản gọi là "Túi" trong giao diện | Nhất quán với ẩn dụ thương hiệu; cần kiểm chứng người dùng thử có hiểu không (đổi lại "Ví" nếu gây rối) |
| D-011 | Không chuỗi ngày reset; thay bằng lịch ngày đã ghi + "Không chi gì" | Tha thứ, không áp lực |
| D-012 | Backup v1 là JSON chữ thường có checksum; mã hóa mật khẩu là P2 | Giảm rủi ro mất dữ liệu do quên mật khẩu; có cảnh báo lưu nơi riêng tư |

### 17.2 Câu hỏi mở (Product Owner trả lời, có mặc định để không chặn Sprint 0)

| Câu hỏi | Mặc định nếu chưa trả lời |
|---|---|
| Tên cuối cùng sau khi kiểm tra? | Magic Pocket |
| Có phát hành lên Google Play không? | Không trong v1 (D-008) |
| Màu nhấn thương hiệu? | Designer đề xuất ở S0 |
| Phím "tr" thay "000" ở chế độ nghìn? | Thử ở S1, bỏ nếu thấy rối |
| Mặc định đơn vị là nghìn hay đồng? | Nghìn (đánh giá lại ở G1 theo R2) |
| Giờ tổng kết tuần? | 20:00 Chủ nhật |
| Có cần mã hóa backup trong v1? | Không (P2) |
| Có cho tắt xúc giác trong app? | Chưa (D-009) |

---

## 18. Phụ lục

### 18.1 Dữ liệu seed

Túi: "Tiền mặt" (CASH, số dư khởi tạo 0).

| Danh mục chi (thứ tự mặc định) | iconKey gợi ý |
|---|---|
| Ăn uống | restaurant |
| Cà phê | coffee |
| Đi lại | commute |
| Nhà ở | home |
| Hóa đơn | receipt |
| Mua sắm | shopping |
| Giải trí | movie |
| Sức khỏe | health |
| Học tập | school |
| Khác | more |

| Danh mục thu | iconKey gợi ý |
|---|---|
| Lương | payments |
| Thưởng | card_giftcard |
| Thu khác | add_circle |

### 18.2 Bộ chuỗi mẫu (copy deck rút gọn)

| Chỗ | Chuỗi |
|---|---|
| Ô giữ chỗ lần đầu | "Gõ 25 = 25.000 ₫" |
| Dòng khi chưa ghi hôm nay | "Hôm nay chưa ghi gì · Không chi gì" |
| Sau khi đánh dấu | "Hôm nay không chi gì" |
| Nút chính | "Lưu & tiếp" |
| Lưu lỗi | "Chưa lưu được. Thử lại" |
| Dòng phụ sau khi lưu | "Hôm nay đã chi {x} · còn {y}/ngày" |
| Vượt ngân sách | "Đã vượt {x}. Xem các khoản lớn?" |
| Số bất thường | "Cao hơn thường lệ" |
| Thông báo nhắc | "Hôm nay đã chi {x}. Còn khoản nào chưa ghi?" |
| Nút thông báo | "Ghi nhanh" · "Không chi hôm nay" |
| Tạm dừng nhắc | "Mình đã tạm dừng nhắc. Bật lại ở Cài đặt." |
| Tổng kết tuần | "Tuần này: chi {x} ({±n}%) · ghi {d}/7 ngày" |
| Lịch ngày đã ghi | "Đã ghi {d}/{n} ngày" |
| Điều chỉnh số dư | "Số dư thực tế của túi {tên} là bao nhiêu?" → "Chênh lệch: {±x}" |
| Cảnh báo backup | "File chứa dữ liệu tài chính dạng chữ thường. Hãy lưu ở nơi riêng tư." |
| Trạng thái rỗng lịch sử | "Chưa có khoản nào. Thử ghi một khoản đầu tiên nhé." |

### 18.3 Thuật ngữ

| Thuật ngữ | Nghĩa |
|---|---|
| Túi | ví/tài khoản (`pocket`) |
| Khoản | giao dịch (`txn`) |
| Ghi nhanh | vòng lặp nhập → lưu → nhập tiếp |
| Không chi gì | đánh dấu ngày không có khoản chi (`day_mark`) |
| Chưa phân loại | khoản có `categoryId = null` |
| Điều chỉnh số dư | giao dịch ADJUSTMENT làm khớp số dư với thực tế |
| Tổng kết tuần | bản tóm tắt tuần Hai-CN, thẻ và thông báo |
| RC | release candidate (bản ứng viên phát hành) |

### 18.4 Nguồn tham chiếu

- Google, hướng dẫn đo hiệu năng và thời gian khởi động (mục tiêu khởi động nguội < 500 ms): developer.android.com/studio/profile/measuring-performance; ngưỡng bị gắn cờ của Play Console: developer.android.com/google/play/vitals/launch-time
- Google Design, nghiên cứu Material 3 Expressive (hành động chính to, nổi, sát bàn phím): design.google/library/expressive-material-design-google-research
- BJ Fogg, Fogg Behavior Model và Tiny Habits (động lực, khả năng, lời nhắc; neo vào thói quen có sẵn): behaviordesign.stanford.edu/resources/fogg-behavior-model
- Duolingo Blog, streak và widget (cơ chế tha thứ, widget có trạng thái): blog.duolingo.com/how-duolingo-streak-builds-habit, blog.duolingo.com/widget-feature
- Apple Design Awards 2024 (Copilot Money là finalist): developer.apple.com/design/awards/2024
- Android, nguyên tắc thiết kế xúc giác: source.android.com/docs/core/interaction/haptics/haptics-ux-design, developer.android.com/develop/ui/views/haptics/haptics-principles
- Android Developers Blog, AppFunctions (giai đoạn sớm): developer.android.com/blog/posts/the-intelligent-os-making-ai-agents-more-helpful-for-android-apps
- Antigravity docs (rules, skills, Planning mode, Artifact Review): antigravity.google/docs
