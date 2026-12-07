# MAGIC POCKET — Kế hoạch triển khai chi tiết (bản cho team)

| | |
|---|---|
| Sản phẩm | **Magic Pocket** — app Android sổ quỹ cá nhân nhiều túi độc lập, ghi siêu nhanh, riêng tư, dùng offline |
| Phiên bản tài liệu | 2.0 (tinh giản mô hình: bỏ danh mục, bỏ chuyển khoản, bỏ ngân sách/thói quen phức tạp; gộp Lịch sử + Tổng quan vào Túi tiền 2 tầng) |
| Đối tượng đọc | Product/UX, Designer, Android engineers, QA |
| Trạng thái | Đã chốt định hướng v2.0 (xem quyết định D-013..D-017 ở mục 17). Sẵn sàng lập kế hoạch refactor |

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
13. Lộ trình triển khai / refactor
14. Rủi ro
15. Phát hành và vận hành
16. Số liệu và dogfood
17. Nhật ký quyết định và câu hỏi mở
18. Phụ lục

---

## 1. Tổng quan sản phẩm

### 1.1 Tầm nhìn

> Ghi một khoản thu/chi nhanh đến mức không phải suy nghĩ, và luôn biết ngay mỗi túi tiền còn bao nhiêu.

Magic Pocket là app một người dùng, một máy, không tài khoản, không đám mây, không quảng cáo. Dữ liệu ở hoàn toàn trên điện thoại. App tập trung vào đúng hai việc cốt lõi: **ghi dòng tiền (+/−) trong 2 chạm** và **theo dõi số dư + lịch sử từng Túi tiền độc lập**.

### 1.2 Người dùng và công việc cần làm (JTBD)

- **Người dùng mục tiêu:** người đi làm hoặc sinh viên ở Việt Nam, giữ tiền ở nhiều nguồn độc lập (tiền mặt, ngân hàng, ví điện tử…), đã bỏ các app sổ chi tiêu cũ vì thấy rườm rà khi phải chọn danh mục, phân loại hay chuyển qua lại giữa nhiều tab.
- **Công việc chính:** "Khi tôi vừa tiêu hoặc nhận tiền, tôi muốn gõ số và bấm Lưu trong vài giây mà không phải phân loại, để lúc nào cũng biết mỗi túi tiền đang còn bao nhiêu và vừa có khoản nào."
- **Công việc phụ:** ghi thêm ghi chú tự do để nhớ ý nghĩa khoản tiền khi cần; ghi bù cuối ngày; điều chỉnh số dư khi tiền thật lệch; không mất dữ liệu khi đổi máy.

### 1.3 Thước đo thành công

| Nhóm | Thước đo | Ngưỡng mục tiêu (v2.0) |
|---|---|---|
| Tốc độ | Khoản thu/chi chuẩn: số chạm | ≤ 3 (`−`/`+` → gõ số → Lưu) |
| Tốc độ | Khởi động nguội tới lúc gõ được | < 500 ms trên máy tham chiếu |
| Chất lượng nhập | Khoản bị sửa hoặc hoàn tác trong 1 phút sau khi lưu | < 8% |
| Tin cậy | Lỗi mất dữ liệu | 0 |
| Ổn định | Phiên không crash trong dogfood | ≥ 99,5% |
| Độ gọn | Kích thước APK release | ≤ 10 MB |

### 1.4 Bối cảnh cạnh tranh

- Thị trường sổ chi tiêu rất đông, đa số phình to tính năng (danh mục phức tạp, biểu đồ, ngân sách, AI, quét hóa đơn, đồng bộ đám mây).
- **Định vị của Magic Pocket:** thắng bằng **sự tối giản triệt để** — (1) vòng lặp ghi 2 chạm không danh mục, (2) mô hình nhiều Túi tiền độc lập cực kỳ dễ hiểu, (3) riêng tư tuyệt đối (offline, không quyền INTERNET), (4) cực nhẹ.
- Các tính năng phức tạp hơn (tự động đọc thông báo ngân hàng, quét VietQR…) giữ ở backlog (mục 3.3), chỉ làm khi dogfood cho thấy thật sự cần.

### 1.5 Tên và thương hiệu

- **Magic Pocket** gợi hình ảnh cái túi "bỏ vào là xong". Ẩn dụ này là trung tâm của toàn bộ app: ví/tài khoản gọi là **"Túi"**; tab quản lý chính là **"Túi tiền"**; khoản vừa lưu hiện như vừa "vào/ra túi".
- **Cần kiểm tra trước khi cam kết tên** (việc của PO):
  - Tra Google Play, App Store, tên miền, mạng xã hội, và cơ sở dữ liệu nhãn hiệu của Cục Sở hữu trí tuệ Việt Nam.
  - "Túi thần kì" là hình ảnh gắn với Doraemon. Tên "Magic Pocket" bản thân là cụm từ chung, nhưng **tuyệt đối không dùng** hình ảnh, màu chủ đạo (xanh dương/trắng, nửa vòng tròn ở bụng, chuông), nhân vật hay câu chữ của Doraemon trong icon, giao diện, store listing.
  - "Magic Pocket" cũng là tên hệ thống lưu trữ nội bộ của Dropbox; vẫn nên tra để chắc chắn không có xung đột.
- Giữ tên ở **một nơi duy nhất** trong code (`app_name`, `applicationId`, scheme deeplink) để đổi được nếu phải.

---

## 2. Nguyên tắc sản phẩm và trải nghiệm

### 2.1 Nguyên tắc

| Nguyên tắc | Cụ thể |
|---|---|
| Ghi một khoản ≤ 3 chạm | chọn `−` (Chi) hoặc `+` (Thu) → gõ số tiền → bấm **Lưu**; bắt buộc chọn dấu để không ghi nhầm chiều tiền |
| Mở app là nhập được ngay | màn Nhập là màn đầu tiên, bàn phím số sẵn sàng, không màn chào |
| Không danh mục, không ma sát phân loại | không có khái niệm danh mục ở bất kỳ đâu; chỉ dùng **Ghi chú tự do** khi người dùng muốn nhớ ý nghĩa khoản tiền |
| Tối giản tuyệt đối | màn Nhập chỉ gồm số tiền thật to, 1 dòng nhỏ (`Ngày · Túi · Ghi chú`) và bàn phím số; chấp nhận khoảng trắng thoáng mắt |
| Nút Lưu cố định | nút lưu ở mọi màn hình và hộp thoại đều hiển thị thống nhất là **"Lưu"** |
| Không chặn người dùng | không hộp thoại xác nhận trong vòng lặp nhập; nhầm thì bấm Hoàn tác |
| Phản hồi tức thì và dễ chịu | lưu xong là thấy kết quả; xúc giác và chuyển động ngắn; không loading |
| Luôn hiện giá trị thật | gõ "25" hiện `= 25.000 ₫` kèm rõ dấu `−` hoặc `+` |
| Số liệu đáng tin | mỗi túi độc lập và luôn có "Điều chỉnh số dư" ngay trong màn chi tiết túi |
| Dữ liệu không mất | backup dễ thấy, restore an toàn |
| Gọn | chỉ 2 tab chính (**Nhập** và **Túi tiền**), ít cài đặt, ít chữ |

### 2.2 Guardrails (không vượt)

- Không danh mục, không màn phân loại, không chuyển khoản chéo giữa các túi.
- Không chuỗi ngày (streak), không huy hiệu/điểm, không ngôn ngữ gây tội lỗi hay thúc ép.
- Không ngân sách tháng, không cảnh báo vượt chi, không tổng kết tuần hay insight phán xét.
- Tối đa **1 thông báo nhắc cuối ngày** (tùy chọn, mặc định tắt); bị bỏ qua thì thưa dần rồi tự dừng, kèm một dòng giải thích trong app.
- Không âm thanh mặc định bật; không hiệu ứng ăn mừng quá đà; hiệu ứng không bao giờ chặn việc gõ tiếp.
- Không SDK analytics/quảng cáo/theo dõi. Không quyền `INTERNET` trong bản release.

### 2.3 Ngân sách trải nghiệm

| Hạng mục | Mục tiêu |
|---|---|
| Khởi động nguội → gõ được | < 500 ms (mốc Google; ấm < 200 ms, nóng < 150 ms) |
| Bấm "Lưu" → sẵn sàng khoản kế | cảm giác tức thì, không rớt khung hình |
| Hiệu ứng lưu | 200–300 ms, không chặn gõ |
| Cuộn lịch sử trong một túi | mượt với ≥ 5.000 giao dịch |
| Kích thước APK release | ≤ 10 MB |
| Vùng chạm | ≥ 48 dp |

"Máy tham chiếu": một máy tầm trung hiện hành và một máy cũ RAM 3–4 GB của team. Mọi mục tiêu đo trên cả hai.

---

## 3. Phạm vi và tiêu chí phát hành

### 3.1 Trong phạm vi v2.0

1. **Màn Nhập tối giản**: 1 luồng nhập duy nhất không có dấu mặc định (trung tính); người dùng bấm `+` (Thu, xanh lá) hoặc `−` (Chi, đỏ dịu) trên bàn phím để xác định chiều tiền (nhập trước hay đổi dấu sau khi gõ số đều được); chọn nhanh Ngày, Túi, Ghi chú tự do; dòng "khoản vừa lưu" kèm Hoàn tác & chạm để sửa; nút chính luôn là **"Lưu"** đổi màu theo dấu.
2. **Màn Túi tiền (2 tầng — hợp nhất Lịch sử + Tổng quan + Quản lý túi)**:
   - *Tầng 1*: Danh sách các Túi tiền độc lập kèm số dư hiện tại, tổng thu/chi trong tháng theo bộ chọn tháng, và thao tác quản lý túi (thêm, sửa, sắp xếp, lưu trữ).
   - *Tầng 2*: Chi tiết từng túi — danh sách lịch sử giao dịch theo ngày của riêng túi đó, tìm kiếm theo ghi chú/số tiền, lọc Thu/Chi, sửa, xóa kèm Hoàn tác, lặp lại khoản, và **Điều chỉnh số dư**.
3. **Lối tắt ngoài app**: App Shortcuts ("Thêm chi", "Thêm thu"), Widget Glance gọn, Quick Settings Tile.
4. **Nhắc cuối ngày thích ứng** (tùy chọn, mặc định tắt) + hướng dẫn tắt tối ưu pin theo hãng máy.
5. **Backup/Restore JSON, Export CSV, Khóa app** (sinh trắc học / PIN + chế độ ghi nhanh khi đang khóa).
6. **Nền tảng**: Dark mode, dynamic color, themed icon, tiếng Việt, accessibility.

### 3.2 Đã loại bỏ / Không làm

- **Loại bỏ hoàn toàn khỏi sản phẩm**: Danh mục (và chip Cà phê/Ăn uống…), Gợi ý danh mục thông minh, Phân loại nhanh, Quản lý danh mục, Biểu đồ chi theo danh mục, Chuyển khoản giữa các túi (`TRANSFER`), Phép tính cộng/trừ trên bàn phím (`25+15`), Ngân sách tháng & cảnh báo 80%/100%, "Không chi gì" (`day_mark`), Lịch ngày đã ghi, Tổng kết tuần, Nhận xét thông minh (Insights), Cảnh báo số bất thường theo danh mục.
- **Không làm**: Đăng nhập, đồng bộ đám mây, backend, đa tiền tệ, quảng cáo, chuỗi ngày/huy hiệu, mục tiêu tiết kiệm, chia tiền nhóm, đính ảnh hóa đơn, OCR, analytics/crash SDK bên thứ ba, đa ngôn ngữ ngoài tiếng Việt, mã hóa DB riêng.

### 3.3 Backlog tương lai (chỉ làm khi dogfood cho thấy thiếu)

| Ý tưởng | Ghi chú |
|---|---|
| Bắt thông báo ngân hàng thành khoản "chờ duyệt" | Giảm ma sát nhập liệu; không dùng `READ_SMS` |
| Quét VietQR | Điền sẵn số tiền, ghi chú |
| Giao dịch định kỳ | Tiền nhà, internet |
| Mã hóa backup bằng mật khẩu | AES-GCM, không lưu mật khẩu |
| Bản tiếng Anh | |

### 3.4 Tiêu chí phát hành (Go/No-go ở cổng G2)

- Mọi story P0 xong và đạt tiêu chí chấp nhận; story P1 xong hoặc có quyết định hoãn bằng văn bản.
- 0 lỗi mất dữ liệu đang mở; 0 lỗi nghiêm trọng (crash khi lưu, số dư túi sai).
- Đạt các ngưỡng hiệu năng ở 1.3 và 2.3.
- Danh sách kiểm tra phát hành (mục 15.4) đạt 100%.
- Audit accessibility cơ bản đạt (mục 11.6).

---

## 4. Kịch bản người dùng chính

| ID | Kịch bản | Mong đợi |
|---|---|---|
| J1 | **Vừa trả tiền cà phê**, mở app (hoặc chạm widget) | màn Nhập mở sẵn bàn phím ở trạng thái trung tính → bấm `−` → gõ `25` → bấm **Lưu** (màu đỏ dịu) → xong trong 3 chạm; nếu muốn nhớ thì bấm `Ghi chú` gõ "cf sáng" |
| J2 | **Nhận tiền / Thu nhập** | mở màn Nhập → bấm `+` (chuyển xanh lá) → gõ `500` → bấm **Lưu** (màu xanh lá) |
| J3 | **Ghi bù cuối ngày** nhiều khoản | ngày và túi giữ nguyên giữa các lần bấm **Lưu**; có dòng "khoản vừa lưu" để bấm `↶` hoàn tác hoặc chạm để sửa ngay |
| J4 | **Kiểm tra tiền & xem lịch sử** | sang tab **Túi tiền** → thấy ngay số dư và thu/chi tháng của từng túi (*Tiền mặt*, *Ngân hàng*…) → chạm vào 1 túi để xem lịch sử giao dịch riêng của túi đó và tìm theo ghi chú |
| J5 | **Số dư lệch** vì quên ghi hoặc rút tiền mặt | vào túi tương ứng → chạm **Điều chỉnh số dư** → nhập số thực tế → xem chênh lệch `±` → xác nhận |
| J6 | **Đổi điện thoại** | xuất backup JSON ở máy cũ, restore ở máy mới, mọi túi và giao dịch giống hệt; file lỗi không làm mất dữ liệu hiện có |

---

## 5. Đặc tả chức năng theo epic

**Quy ước:** Ưu tiên P0 (bắt buộc), P1 (nên có), P2 (có thì tốt).

### E1. Nhập nhanh (Capture)

Bố cục màn Nhập (tối giản tuyệt đối):

```text
┌──────────────────────────────┐
│ ↶ −25k · Túi Tiền mặt      ⚙ │  "khoản vừa lưu" (mờ, chạm để sửa) + nút Cài đặt
│                              │
│                              │  (khoảng trắng thoáng mắt)
│         − 25    × nghìn      │  dấu −/+ rõ ràng + số tiền cực lớn + chip đơn vị
│        = −25.000 ₫           │  giá trị thật, luôn hiện
│                              │
│                              │
│ Hôm nay · Túi Tiền mặt · Ghi chú│ dòng tùy chọn thu gọn
│                              │
│  7   8   9    ⌫              │
│  4   5   6    +              │  + chọn Thu (xanh lá, nổi khi chọn)
│  1   2   3    −              │  − chọn Chi (đỏ dịu, nổi khi chọn)
│  tr  0   .     [   Lưu   ]   │  nút "Lưu" (xanh khi +, đỏ khi −, mờ khi chưa chọn dấu)
└──────────────────────────────┘
     [ Nhập ]         [ Túi tiền ]
```

| ID | Câu chuyện | P | Tiêu chí chấp nhận |
|---|---|---|---|
| MP-101 | Mở app và gõ số tiền ngay | P0 | Màn Nhập là màn đầu; bàn phím tự làm (không dùng bàn phím hệ thống); số tiền hiển thị lớn kèm dấu `−` hoặc `+` rõ ràng; luôn có dòng `= −X ₫` / `= +X ₫` định dạng vi-VN; không có màn chào/onboarding; khoảng trống phía trên thoáng mắt, không chèn danh mục |
| MP-102 | Nhập theo đơn vị nghìn/đồng và chọn chiều Thu/Chi trên bàn phím | P0 | Mặc định đơn vị nghìn (`K`), **chưa chọn dấu (trung tính)**; bắt buộc chọn `+` (Thu) hoặc `−` (Chi) thì nút **Lưu** mới bật (nếu đã gõ số mà chưa chọn dấu thì nút Lưu vẫn mờ kèm dòng gợi ý ngắn chọn `+` hoặc `−`); phím `+`/`−` nhập trước hay bấm sau khi đã gõ số đều đặt/đổi dấu ngay lập tức (không cần xóa số); bỏ phép tính biểu thức `a+b`; màu sắc tương ứng đồng bộ ở 3 chỗ: phím `+` (xanh lá) / `−` (đỏ dịu), số tiền hiển thị, và nút **Lưu**; giữ `⌫` để xóa sạch cả số lẫn dấu; chi tiết ở 9.1 |
| MP-105 | Ngày, Túi, Ghi chú gọn một dòng | P0 | Dòng `Hôm nay · Túi X · Ghi chú`; chạm `Hôm nay` hiện chip `Hôm nay / Hôm qua / Hôm kia / Chọn ngày`; chạm túi mở bottom sheet chọn túi; chạm `Ghi chú` mở ô nhập ghi chú tự do (có gợi ý nhanh từ ghi chú cũ, không dùng để phân loại thống kê); **ngày và túi giữ nguyên giữa các lần Lưu** |
| MP-106 | Lưu giao dịch | P0 | Mọi lối thêm giao dịch đi qua `AddTransaction`; nút chính luôn hiển thị cố định **"Lưu"** (kể cả khi thêm mới hay sửa), đổi màu xanh lá khi `+` và đỏ dịu khi `−`; sau khi Lưu ở chế độ thêm mới: reset số tiền, ghi chú và **reset dấu về trung tính (chưa chọn dấu)**, giữ nguyên ngày và túi; lỗi ghi DB: giữ nguyên dữ liệu nhập, hiện "Chưa lưu được" kèm Thử lại; không mất khoản vừa lưu nếu app bị kill ngay sau đó |
| MP-107 | Dòng "khoản vừa lưu" | P0 | Nằm trên cùng màn Nhập (cùng hàng nút Cài đặt `⚙`), không che bàn phím/nút Lưu; hiện tóm tắt khoản vừa lưu (ví dụ `−25k · Túi Tiền mặt` hoặc kèm ghi chú ngắn nếu có) + nút `↶` hoàn tác; chạm thân dòng mở sửa; khi chưa có khoản nào hôm nay hiển thị gọn trạng thái trống (không có nút "Không chi gì") |
| MP-108 | Khoảnh khắc lưu | P1 | Xúc giác xác nhận bằng hằng số hệ thống; con số trượt nhẹ lên dòng "khoản vừa lưu"; 200–300 ms; có thể gõ tiếp trong lúc hiệu ứng chạy; tôn trọng cài đặt rung và giảm chuyển động của hệ thống; âm thanh tùy chọn, mặc định tắt |
| MP-112 | Khôi phục bản nháp | P1 | Nếu app bị kill khi đang gõ, mở lại trong 10 phút thì khôi phục số tiền, chiều `−`/`+`, túi, ghi chú |
| MP-114 | Gợi ý lần đầu | P1 | Lần đầu mở: ô giữ chỗ "Gõ 25 = 25.000 ₫"; tự mất sau khoản đầu tiên |
| MP-115 | Khởi động nhanh | P0 | `Application.onCreate` gần như trống; DB mở nền ngay khi Activity khởi tạo; màn splash hệ thống giữ tới khi snapshot cài đặt (đơn vị nhập, túi mặc định) sẵn sàng (timeout an toàn 300 ms); Baseline Profile |

### E2. Túi tiền & Lịch sử (Hợp nhất Lịch sử + Tổng quan + Quản lý túi — 2 tầng)

Bố cục **Tầng 1 — Danh sách Túi tiền**:

```text
┌──────────────────────────────┐
│ Túi tiền       ‹ Tháng 12 › +│  chọn tháng + nút thêm túi
│                              │
│ ┌──────────────────────────┐ │
│ │ Tiền mặt           1,2tr │ │  số dư hiện tại (tính bằng query)
│ │ Thu +2,0tr · Chi −800k › │ │  thu/chi tháng đang chọn của riêng túi này
│ └──────────────────────────┘ │
│ ┌──────────────────────────┐ │
│ │ Ngân hàng         14,5tr │ │
│ │ Thu +18tr · Chi −3,5tr › │ │
│ └──────────────────────────┘ │
│                              │
│ Đã lưu trữ (nếu có) ▾        │
└──────────────────────────────┘
     [ Nhập ]         [ Túi tiền ]
```

Bố cục **Tầng 2 — Chi tiết & Lịch sử 1 Túi** (khi bấm vào 1 túi ở Tầng 1):

```text
┌──────────────────────────────┐
│ ← Tiền mặt   [Điều chỉnh] ⋮  │  sửa/lưu trữ/xóa túi + điều chỉnh số dư 1 chạm
│ Số dư: 1.200.000 ₫           │
│ ‹ Tháng 12 › Thu +2tr · Chi −800k
│ [ Tìm theo ghi chú / số tiền ]  [Tất cả|Chi|Thu]
│                              │
│ Hôm nay              −75.000 ₫│
│   −25.000 ₫  cf sáng         │  chạm để sửa, vuốt để xóa (có Hoàn tác)
│   −50.000 ₫  ăn trưa         │
│ Hôm qua             +500.000 ₫│
│  +500.000 ₫  (không ghi chú) │
└──────────────────────────────┘
```

| ID | Câu chuyện | P | Tiêu chí chấp nhận |
|---|---|---|---|
| MP-201 | Tầng 1: Danh sách Túi tiền độc lập & tổng quan theo túi | P0 | Hiển thị tất cả túi đang hoạt động kèm **số dư hiện tại** (tính bằng query, không lưu cứng) và **tổng Thu / Chi trong tháng đang chọn** của từng túi; có bộ chọn tháng (`‹ Tháng MM/YYYY ›`); các túi hoạt động độc lập (không có chuyển khoản chéo) |
| MP-202 | Quản lý túi ngay trên tab Túi tiền | P0 | Thêm/sửa tên túi, loại (`Tiền mặt`, `Ngân hàng`, `Ví điện tử`, `Thẻ`, `Khác`), số dư khởi tạo; kéo/chuyển thứ tự; nếu túi đã có giao dịch thì chỉ cho **Lưu trữ** (không xóa); mục "Đã lưu trữ" thu gọn ở dưới để xem lại hoặc bỏ lưu trữ; seed sẵn 1 túi "Tiền mặt"; nút lưu trong dialog/sheet luôn là **"Lưu"** |
| MP-203 | Tầng 2: Xem lịch sử giao dịch riêng của từng túi | P0 | Bấm vào 1 túi ở Tầng 1 mở màn chi tiết túi đó; hiển thị số dư + tóm tắt Thu/Chi tháng + danh sách giao dịch nhóm theo ngày (`Hôm nay`, `Hôm qua`, `dd/MM`) kèm tổng ròng hoặc tổng chi/thu ngày; hiển thị ghi chú tự do nếu có |
| MP-204 | Tìm kiếm & lọc trong túi | P1 | Tìm theo ghi chú và số tiền; lọc theo `Tất cả / Chi / Thu`; chọn tháng; kết hợp được |
| MP-205 | Sửa, Xóa kèm Hoàn tác & Lặp lại khoản | P0 | Chạm khoản mở màn Nhập ở chế độ sửa (nút lưu vẫn là **"Lưu"**); vuốt để xóa kèm Hoàn tác (chèn lại đúng id và thời gian); tùy chọn "Lặp lại khoản này" mở màn Nhập điền sẵn số tiền, chiều `−`/`+`, túi, ghi chú, ngày hôm nay; số dư túi cập nhật tức thì |
| MP-206 | Điều chỉnh số dư | P0 | Nút **Điều chỉnh số dư** đặt dễ chạm ngay trên màn chi tiết túi; nhập "Số dư thực tế là X" → hiện chênh lệch `±` → xác nhận tạo giao dịch `ADJUSTMENT` có dấu; `ADJUSTMENT` cập nhật số dư nhưng **không tính vào tổng Thu/Chi tháng**; có thể hoàn tác hoặc xóa |
| MP-207 | Hiệu năng danh sách | P0 | Cuộn mượt với 5.000+ giao dịch giả trong một túi; dùng khóa ổn định; truy vấn theo cửa sổ thời gian/tháng |

### E3. Lối tắt ngoài app

| ID | Câu chuyện | P | Tiêu chí chấp nhận |
|---|---|---|---|
| MP-801 | App Shortcuts | P0 | 2 shortcut tĩnh: **"Thêm chi"** (`type=expense`) và **"Thêm thu"** (`type=income`); mở thẳng màn Nhập qua deeplink (10.1), không có shortcut động theo danh mục |
| MP-802 | Widget Glance gọn | P0 | Hiển thị gọn tổng chi hôm nay (hoặc "Hôm nay chưa ghi" khi chưa có giao dịch) + nút `+` mở thẳng màn Nhập; không icon mặt mếu/giọng hối thúc; cập nhật sau mỗi lần lưu/sửa/xóa; tự làm mới lúc 00:00; hỗ trợ dark mode/dynamic color; khi bật khóa app không lộ số dư túi |
| MP-803 | Quick Settings Tile | P1 | Bấm tile mở thẳng màn Nhập; tuân thủ API của `targetSdk` hiện hành |

### E4. Nhắc nhở cuối ngày (Tùy chọn, mặc định tắt)

| ID | Câu chuyện | P | Tiêu chí chấp nhận |
|---|---|---|---|
| MP-901 | Nhắc cuối ngày thích ứng | P1 | Theo máy trạng thái ở 9.3; mặc định tắt, giờ mặc định 21:00 khi bật; bỏ qua nếu hôm nay đã có giao dịch; 1 nút hành động **[Ghi nhanh]** (không có "Không chi hôm nay"); tối đa 1 thông báo/ngày; bị bỏ qua thì thưa dần rồi tự dừng; đổi múi giờ/giờ hệ thống thì lập lịch lại |
| MP-902 | Xin quyền thông báo đúng lúc | P0 | Chỉ xin `POST_NOTIFICATIONS` khi người dùng bật nhắc, kèm một câu giải thích; bị từ chối thì công tắc phản ánh đúng trạng thái và dẫn tới cài đặt hệ thống |
| MP-904 | Hướng dẫn tối ưu pin | P1 | Màn Cài đặt có mục "Nhắc không hiện?" mở hướng dẫn tắt tối ưu pin cho các hãng máy phổ biến |

### E5. Backup và Export

| ID | Câu chuyện | P | Tiêu chí chấp nhận |
|---|---|---|---|
| MP-1001 | Xuất backup JSON | P0 | Định dạng ở 10.3; lưu qua Storage Access Framework; có checksum SHA-256; cảnh báo rõ "file chứa dữ liệu tài chính dạng chữ thường, hãy lưu nơi riêng tư" |
| MP-1002 | Restore an toàn | P0 | Quy trình ở 10.4; kiểm tra định dạng, phiên bản, checksum, toàn vẹn tham chiếu `pocketId`; hiện tóm tắt số túi & số khoản trước khi ghi đè; tự tạo bản an toàn trước; ghi trong một Room transaction (lỗi thì rollback, dữ liệu cũ nguyên vẹn) |
| MP-1003 | Export CSV | P1 | Cột ở 10.5 (`date,time,type,amount_vnd,pocket,note`); UTF-8 có BOM; mở đúng tiếng Việt trong Excel/Google Sheets; chống formula injection; chọn khoảng thời gian |
| MP-1004 | Trạng thái backup | P1 | Hiện "Lần backup gần nhất: …" ở Cài đặt |
| MP-1005 | Mã hóa backup bằng mật khẩu | P2 | AES-GCM, khóa dẫn xuất PBKDF2/Argon2, salt và nonce ngẫu nhiên; sai mật khẩu không làm hỏng dữ liệu; không lưu mật khẩu |

### E6. Khóa app

| ID | Câu chuyện | P | Tiêu chí chấp nhận |
|---|---|---|---|
| MP-1101 | Khóa bằng sinh trắc/PIN | P1 | Mặc định tắt; bật thì khóa khi vào nền sau khoảng thời gian chọn (mặc định 30 giây); ẩn nội dung trong màn recents khi khóa bật; `BiometricPrompt` kèm PIN dự phòng; nút lưu PIN là **"Lưu"** |
| MP-1102 | Ghi nhanh khi đang khóa | P1 | Từ widget/shortcut/tile vẫn mở được màn Nhập ở chế độ "chỉ thêm" (ẩn số dư túi và tab Túi tiền) cho tới khi mở khóa |

### E7. Cài đặt và lần đầu

| ID | Câu chuyện | P | Tiêu chí chấp nhận |
|---|---|---|---|
| MP-1201 | Màn Cài đặt tối giản | P0 | Gồm: Đơn vị nhập mặc định (`× nghìn` / `× đồng`), Phản hồi rung nhẹ, Âm thanh khi lưu, Nhắc ghi cuối ngày (+ Hướng dẫn pin), Khóa ứng dụng, Sao lưu / Khôi phục & Export CSV, Về ứng dụng & Nhật ký lỗi (bỏ Danh mục, Ngân sách tháng, Gợi ý danh mục, Tổng kết tuần, Cảnh báo ngân sách; Quản lý túi đã đưa ra tab chính **Túi tiền**) |
| MP-1202 | Trải nghiệm lần đầu | P1 | Không onboarding; gợi ý tại chỗ (MP-114); seed sẵn 1 túi "Tiền mặt" |
| MP-1206 | Nhật ký lỗi cục bộ | P2 | Màn ẩn trong Về app: xem/sao chép log lỗi kỹ thuật (không chứa số tiền/ghi chú/tên túi) |

### E8. Nền tảng và chất lượng xuyên suốt

| ID | Câu chuyện | P | Tiêu chí chấp nhận |
|---|---|---|---|
| MP-1301 | Accessibility | P0 | Theo 6.6 |
| MP-1302 | Giảm chuyển động và xúc giác theo hệ thống | P1 | Đọc hệ số animation hệ thống; bằng 0 thì bỏ chuyển động, giữ trạng thái cuối; tôn trọng cài đặt rung hệ thống |
| MP-1303 | Giao diện hệ thống | P1 | Dark mode, dynamic color, themed icon, edge-to-edge, cử chỉ quay lại |
| MP-1304 | Hiệu năng | P0 | Baseline Profile; Macrobenchmark khởi động nguội, lưu, cuộn; đạt ngân sách 2.3 |
| MP-1305 | Chuỗi văn bản | P0 | 100% chuỗi hiển thị trong `strings.xml`; không hardcode; lint chặn |

---

## 6. Hệ thống thiết kế, chuyển động, xúc giác, giọng văn

### 6.1 Token và thành phần

- Material 3, dynamic color, có bảng màu dự phòng khi hệ thống không hỗ trợ.
- Typography: số tiền dùng chữ số cùng độ rộng (`tabular figures`) để không nhảy khi gõ/cuộn số; thang chữ rất lớn cho ô nhập số tiền vì màn Nhập rất thoáng.
- Phân biệt chiều tiền & màu sắc tương ứng đồng bộ ở 3 thành phần trên màn Nhập:
  - **Thu (`+`)**: màu **Xanh lá** (`#15803D` light / `#4ADE80` dark) trên phím `+` (nổi rõ khi chọn), số tiền lớn + dòng `= +X ₫`, và nền nút **Lưu**.
  - **Chi (`−`)**: màu **Đỏ dịu** (`#DC2626` light / `#F87171` dark) trên phím `−` (nổi rõ khi chọn), số tiền lớn + dòng `= −X ₫`, và nền nút **Lưu**.
  - **Chưa chọn dấu (trung tính)**: màu chữ mặc định, nút **Lưu** ở trạng thái mờ (disabled) kèm gợi ý nhỏ chọn `+` hoặc `−` nếu đã có số.
- Khoảng cách theo lưới 4 dp. Vùng chạm tối thiểu 48 dp; phím số và nút **Lưu** lớn hơn rõ rệt.
- Thành phần nền cốt lõi: `AmountKeypad`, `AmountDisplay`, `MoneyText`, `LastSavedLine`, `PocketSheet`, `DateChipsRow`, `EmptyState`. *(Đã bỏ `CategoryChip`, `WeekRecapCard`, `DayDotCalendar`, `MonthlyBudgetDialog`.)*
- Hành động chính ở mọi màn hình/hộp thoại luôn có nhãn thống nhất là **"Lưu"**.

### 6.2 Chuyển động

| Chuyển động | Thời lượng | Quy tắc |
|---|---|---|
| Chữ số số tiền cuộn / đổi dấu | ≤ 120 ms | không làm trễ nhận phím tiếp theo |
| Khoảnh khắc lưu | 200–300 ms | chạy song song với việc reset ô nhập |
| Hoàn tác | ≤ 200 ms | nhẹ, không chặn nhập liệu |
| Chuyển tab/màn | theo mặc định hệ thống | không tự chế animation dài |

Nguyên tắc: **mọi hiệu ứng đều bị ngắt được và không chặn nhập liệu**. Hệ số tốc độ animation của hệ thống bằng 0 thì bỏ hiệu ứng.

### 6.3 Xúc giác (haptics)

- Dùng hằng số xúc giác có sẵn của hệ thống (`HapticFeedbackConstants`); tiết chế.
- Phím số & phím `+`/`−`: nhẹ. Nút **Lưu**: xác nhận rõ hơn một chút. Hoàn tác: nhẹ. Lỗi/không hợp lệ: ngắn.
- Tôn trọng cài đặt rung của hệ thống và công tắc rung trong Cài đặt.

### 6.4 Âm thanh

Tùy chọn "Âm thanh khi lưu", **mặc định tắt**. Một âm ngắn, dịu.

### 6.5 Giọng văn và cách nói

- Ngắn, thân thiện, trung tính; không trách móc, không hối thúc; hạn chế dấu chấm than.
- Từ vựng thống nhất: **Túi** (ví/tài khoản), **khoản** (giao dịch), **Thu (`+`)**, **Chi (`−`)**, **Điều chỉnh số dư**, **Ghi chú**.
- Định dạng tiền gọn: dưới 1.000 → `500₫`; 1.000–999.999 → `25k`, `25,5k`; từ 1.000.000 → `1,5tr`, `1,25tr`. Dạng đầy đủ dùng dấu chấm ngăn nghìn: `25.000 ₫`.
- Ngày: `Hôm nay`, `Hôm qua`, `Hôm kia`, còn lại `dd/MM` (thêm năm nếu khác năm hiện tại).

### 6.6 Accessibility

- TalkBack đọc số tiền tự nhiên kèm chiều ("chi hai mươi lăm nghìn đồng" / "thu năm trăm nghìn đồng"); phím `+` đọc "Chọn thu nhập", phím `−` đọc "Chọn chi tiêu".
- Dòng "khoản vừa lưu": đọc đầy đủ, có hành động tùy chỉnh "Hoàn tác" và "Sửa".
- Hỗ trợ cỡ chữ tới 200% mà không cắt chữ, không chồng chéo.
- Độ tương phản đạt chuẩn ở light và dark; màu không phải kênh thông tin duy nhất (luôn có dấu `−` / `+`).

### 6.7 Nhận diện

- Icon app: hình túi tối giản kèm một tia sáng nhỏ; hỗ trợ themed icon. **Không** dùng nửa vòng tròn trắng trên nền xanh hay bất kỳ yếu tố nhận diện Doraemon.

---

## 7. Kiến trúc kỹ thuật

### 7.1 Module (3 module Gradle + `:benchmark`)

```text
:domain     Kotlin/JVM thuần. Model (Pocket, Transaction, TransactionType, Money),
            interface repository, use case & logic thuần (AddTransaction,
            AmountParser, BalanceMath, ReminderPolicy, DomainValidator),
            Clock/TimeZone, AppResult.
:data       Android library. Room (2 bảng: pocket, txn), DAO, DataStore,
            repository implementation, backup/restore, CSV export, mapper.
:app        Android application. Compose UI, navigation (2 tab chính),
            AppContainer (DI thủ công), widget/tile/shortcuts/reminder/lock.
:benchmark  Macrobenchmark & Baseline Profile.
```

Phụ thuộc: `app → data, domain`; `data → domain`; `domain → (Kotlin stdlib, coroutines-core)`.

Feature là **package** trong `:app`: `feature.entry`, `feature.pockets` (gồm Tầng 1 danh sách Túi & Tầng 2 lịch sử chi tiết từng Túi), `feature.settings`. Luật: package feature không import lẫn nhau; dùng chung qua `ui.components`, `ui.theme`, `ui.navigation`.

### 7.2 Tầng và luồng dữ liệu

- MVVM + luồng một chiều: `UiState` (bất biến), `Event` (UI → ViewModel), `Effect` (một lần: điều hướng, snackbar, xúc giác/âm thanh).
- Repository interface ở `:domain`, implementation ở `:data`. Đọc trả `Flow`; ghi là `suspend` và trả `AppResult`.
- **`AddTransaction` là điểm vào duy nhất** để tạo giao dịch; màn Nhập, widget, deeplink, tile đều đi qua nó.
- Hoàn tác xóa: ViewModel giữ bản ghi đã xóa trong bộ nhớ; hoàn tác = chèn lại đúng id.

### 7.3 DI, điều hướng, luồng

- DI **thủ công**: `AppContainer` trong `Application`, các provider lazy. Không Hilt.
- Navigation Compose type-safe với 2 tab gốc (`Entry`, `Pockets`) + các màn con (`PocketDetail(pocketId)`, `Settings`, `Backup`, `AppLockSetup`, `BatteryGuide`, `AboutLogs`).
- `Dispatchers` và `Clock` truyền qua constructor; không `GlobalScope`, không `runBlocking` trong production; rethrow `CancellationException`.

### 7.4 Chiến lược khởi động (< 500 ms)

1. `Application.onCreate` gần như trống; mọi thứ lazy.
2. `MainActivity.onCreate`: mở DB nền ngay lập tức.
3. Splash Screen hệ thống giữ tối đa 300 ms tới khi đọc xong đơn vị nhập và túi mặc định.
4. Khung đầu hiển thị ngay màn Nhập tối giản + bàn phím số.

### 7.5 Quyền, manifest, bảo mật và riêng tư

- Quyền chỉ gồm: `POST_NOTIFICATIONS` (khi bật nhắc), `USE_BIOMETRIC`, `VIBRATE`. **Không có `INTERNET`** trong release; CI kiểm tra merged manifest. Không `SCHEDULE_EXACT_ALARM`.
- `allowBackup="false"`.
- Deeplink `magicpocket://` **chỉ điền sẵn màn Nhập, không bao giờ tự lưu**.
- Không log số tiền, ghi chú, tên túi ở release.

### 7.6 Build và công cụ

- Gradle Kotlin DSL, version catalog; Room qua KSP; R8 + shrinkResources cho release.
- Spotless (ktlint), Android Lint. Không thêm thư viện ngoài danh sách trong plan khi chưa hỏi.

---

## 8. Mô hình dữ liệu và truy vấn

### 8.1 Bảng (Room) — chỉ còn 2 bảng

**`pocket`**

| Cột | Kiểu | Ghi chú |
|---|---|---|
| id | INTEGER PK autoGenerate | |
| name | TEXT NOT NULL | |
| kind | TEXT NOT NULL | `CASH`, `BANK`, `EWALLET`, `CARD`, `OTHER` |
| initialBalance | INTEGER NOT NULL DEFAULT 0 | đồng |
| sortOrder | INTEGER NOT NULL | |
| isArchived | INTEGER NOT NULL DEFAULT 0 | |
| createdAt | INTEGER NOT NULL | epoch millis |

**`txn`** (tên `txn` tránh từ khóa SQL `TRANSACTION`)

| Cột | Kiểu | Ghi chú |
|---|---|---|
| id | INTEGER PK autoGenerate | |
| type | TEXT NOT NULL | `EXPENSE`, `INCOME`, `ADJUSTMENT` *(đã bỏ `TRANSFER`)* |
| amount | INTEGER NOT NULL | đồng; `> 0` cho `EXPENSE`/`INCOME`; **có dấu (`≠ 0`)** cho `ADJUSTMENT` |
| pocketId | INTEGER NOT NULL | FK → `pocket(id)` |
| note | TEXT NULL | ghi chú tự do, tối đa 200 ký tự |
| occurredAt | INTEGER NOT NULL | epoch millis (UTC) |
| createdAt | INTEGER NOT NULL | epoch millis |
| updatedAt | INTEGER NOT NULL | epoch millis |

*(Đã bỏ hoàn toàn bảng `category`, bảng `day_mark`, cột `txn.categoryId` và `txn.toPocketId`.)*

Chỉ mục: `txn(occurredAt)`, `txn(pocketId, occurredAt)`.

Quy tắc toàn vẹn:
- `pocketId` luôn tham chiếu túi tồn tại và chưa lưu trữ khi thêm mới.
- Không xóa túi còn giao dịch (chỉ cho phép lưu trữ).
- ID `Long` tự tăng; xóa thật; hoàn tác bằng chèn lại cùng id trong phiên.

### 8.2 Cài đặt (DataStore Preferences)

Chỉ giữ các khóa thực sự dùng:
`unit` (`K` | `D`), `defaultPocketId` (`Long?`), `soundOnSave`, `hapticsEnabled`, `reminderEnabled`, `reminderMinuteOfDay`, `reminderState` (`consecutiveIgnored`, `pausedUntilEpochDay`, `stopped`), `lockEnabled`, `lockTimeoutSec`, `lastBackupAt`, `installedAt`, `savedEntryCount`, `draft` (số tiền thô, chiều `EXPENSE`/`INCOME`, `pocketId`, `note`, `timestamp`).

*(Đã bỏ: `monthlyBudget`, `smartSuggestEnabled`, `recapEnabled`, `recapMinuteOfDay`, `recapIgnoredCount`, `chipOrderComputedAt`, `widgetTipDismissed`, `budgetAlerted`, `insightsShown`.)*

### 8.3 Truy vấn then chốt

Số dư từng túi (không lưu cứng):

```sql
SELECT p.id,
       p.initialBalance
     + COALESCE((SELECT SUM(amount) FROM txn WHERE pocketId = p.id AND type = 'INCOME'), 0)
     - COALESCE((SELECT SUM(amount) FROM txn WHERE pocketId = p.id AND type = 'EXPENSE'), 0)
     + COALESCE((SELECT SUM(amount) FROM txn WHERE pocketId = p.id AND type = 'ADJUSTMENT'), 0)
       AS balance
FROM pocket p;
```

Tổng thu/chi theo kỳ `[start, end)` của từng túi (chỉ tính `INCOME` và `EXPENSE`, loại `ADJUSTMENT`):

```sql
SELECT pocketId, type, SUM(amount) AS total
FROM txn
WHERE type IN ('INCOME', 'EXPENSE') AND occurredAt >= :start AND occurredAt < :end
GROUP BY pocketId, type;
```

Lịch sử giao dịch của một túi theo tháng `[start, end)`:

```sql
SELECT *
FROM txn
WHERE pocketId = :pocketId AND occurredAt >= :start AND occurredAt < :end
ORDER BY occurredAt DESC, id DESC;
```

### 8.4 Migration và seed

- `exportSchema = true`; mọi đổi schema phải tăng version, có `Migration` và `MigrationTestHelper`; **cấm `fallbackToDestructiveMigration`**.
- **Chiến lược nâng cấp DB sang schema v2.0**:
  - Tạo `Migration(prev, next)` xóa bảng `category`, `day_mark` và tái tạo bảng `txn` không còn `categoryId`, `toPocketId`; các bản ghi `TRANSFER` cũ (nếu tồn tại trong DB nâng cấp) được tách thành 1 `EXPENSE` ở túi nguồn + 1 `INCOME` ở túi đích (hoặc chuyển sang `ADJUSTMENT` không làm sai số dư từng túi — chốt cụ thể trong Implementation Plan).
- Seed khi tạo DB lần đầu: duy nhất 1 túi **"Tiền mặt"** (`CASH`, `initialBalance = 0`).

---

## 9. Đặc tả logic nghiệp vụ

### 9.1 AmountParser (không biểu thức cộng/trừ)

Cú pháp: `số := chữ_số+ ['.' chữ_số{1,3}] ['tr']` (nhập một con số duy nhất). Chiều giao dịch (`selectedType: TransactionType?`) khởi tạo là `null` (trung tính); phím `+` đặt `INCOME`, phím `−` đặt `EXPENSE` dù bấm trước hay sau khi gõ số.

Quy tắc:
- Chỉ cho phép **Lưu** khi `selectedType != null` (`EXPENSE` hoặc `INCOME`) VÀ giá trị số hợp lệ (`> 0` và `≤ 999.999.999.999` đồng).
- Chế độ **nghìn (`K`)**: giá trị = `n × 1.000` (làm tròn về đồng, half-up); hậu tố `tr` = `n × 1.000.000`. Tối đa 9 chữ số phần nguyên, 3 chữ số thập phân.
- Chế độ **đồng (`D`)**: số nguyên; phím `.` vô hiệu; phím `000` thêm ba chữ số 0; không có `tr`.
- Bấm `⌫` khi chuỗi số rỗng sẽ xóa luôn dấu (`selectedType = null`); nhấn giữ `⌫` xóa cả số lẫn dấu về trung tính.

| Chế độ | Thao tác | Trạng thái & Kết quả |
|---|---|---|
| K | `25` (chưa bấm dấu) | Trung tính `= 25.000 ₫`, nút **Lưu** mờ (nhắc chọn `+` hoặc `−`) |
| K | `−` rồi `25` (hoặc `25` rồi `−`) | Chi `−25.000 ₫` (đỏ dịu), nút **Lưu** bật (đỏ dịu) |
| K | `+` rồi `500` (hoặc `500` rồi `+`) | Thu `+500.000 ₫` (xanh lá), nút **Lưu** bật (xanh lá) |
| K | `−25` rồi bấm `+` | Đổi ngay sang Thu `+25.000 ₫` (xanh lá) |
| K | `−` rồi `1.5` | Chi `−1.500 ₫` |
| K | `+` rồi `1.5tr` | Thu `+1.500.000 ₫` |
| D | `−` rồi `25` rồi `000` | Chi `−25.000 ₫` |
| K | `−` rồi `0` | Không hợp lệ, nút **Lưu** mờ |

### 9.2 Quy tắc thời gian

- Lưu epoch millis (UTC). Ngày/tháng tính theo múi giờ hệ thống tại thời điểm tính; truyền `Clock` vào logic để test.
- Tháng = `[đầu tháng, đầu tháng sau)`.
- `occurredAt` khi tạo: nếu ngày chọn là hôm nay thì thời điểm hiện tại; nếu là ngày khác thì 12:00 giờ địa phương của ngày đó. Sửa giao dịch giữ nguyên giờ trừ khi đổi ngày.
- Đổi múi giờ/giờ hệ thống: tính lại "hôm nay", lập lại lịch nhắc và làm mới widget.

### 9.3 Máy trạng thái nhắc nhở cuối ngày

Trạng thái: `ACTIVE`, `PAUSED(until)`, `STOPPED`.

Mỗi ngày tại giờ nhắc `T` (khi người dùng bật nhắc):
1. Nếu hôm nay đã có ít nhất 1 `txn` → **bỏ qua**.
2. Nếu `STOPPED` → không làm gì. Nếu `PAUSED` và chưa tới `until` → bỏ qua.
3. Ngược lại: gửi thông báo "Hôm nay chưa ghi khoản nào. Ghi nhanh nhé?" kèm 1 nút **[Ghi nhanh]**.
4. Khi người dùng ghi khoản mới hoặc chạm thông báo: `consecutiveIgnored = 0`.
5. Cuối ngày (00:00), nếu thông báo của ngày đó không có phản hồi: `consecutiveIgnored += 1`.
6. `consecutiveIgnored = 2` → `PAUSED` 3 ngày; `consecutiveIgnored ≥ 7` → `STOPPED`, và lần mở app kế tiếp hiện dòng "Mình đã tạm dừng nhắc. Bật lại ở Cài đặt."

Cài đặt kỹ thuật: WorkManager one-time work; không dùng exact alarm.

---

## 10. Hợp đồng tích hợp

### 10.1 Deeplink

Scheme `magicpocket://` (đặt ở một hằng số).

`magicpocket://add?type=expense|income&amount=<đồng>&pocket=<id>&date=YYYY-MM-DD&note=<text>`

| Tham số | Quy tắc |
|---|---|
| `type` | `expense` hoặc `income`; không hợp lệ thì mặc định `expense` |
| `amount` | số nguyên đồng, `1 ≤ amount ≤ trần`; sai thì bỏ qua (ô trống) |
| `pocket` | phải tồn tại và chưa lưu trữ; sai thì bỏ qua |
| `date` | không quá hôm nay + 1 ngày; sai thì mặc định hôm nay |
| `note` | cắt còn 200 ký tự |
| tham số lạ | bỏ qua |

Quy tắc an toàn: deeplink **chỉ điền sẵn** màn Nhập, **không bao giờ tự lưu**.

Đích khác: `magicpocket://pockets` (mở tab Túi tiền).

### 10.2 Thông báo

| Channel id | Tên hiển thị | Độ quan trọng | Dùng cho |
|---|---|---|---|
| `reminder_daily` | Nhắc ghi cuối ngày | mặc định | MP-901 |

*(Đã bỏ channel `recap_weekly` và `budget_alert`.)* Nội dung thông báo **không** chứa số dư túi.

### 10.3 Định dạng backup (JSON, phiên bản 2)

```json
{
  "format": "magicpocket-backup",
  "version": 2,
  "schemaVersion": 2,
  "createdAt": 1767225600000,
  "appVersion": "2.0.0",
  "checksum": "sha256:<hex của trường data đã chuẩn hóa>",
  "data": {
    "pockets": [
      {
        "id": 1,
        "name": "Tiền mặt",
        "kind": "CASH",
        "initialBalance": 0,
        "sortOrder": 0,
        "isArchived": false,
        "createdAt": 1767225600000
      }
    ],
    "transactions": [
      {
        "id": 1,
        "type": "EXPENSE",
        "amount": 25000,
        "pocketId": 1,
        "note": "cf sáng",
        "occurredAt": 1767240000000,
        "createdAt": 1767240001000,
        "updatedAt": 1767240001000
      }
    ],
    "settings": {
      "unit": "K"
    }
  }
}
```

Tên file gợi ý: `magicpocket-backup-YYYYMMDD-HHmm.json`.

### 10.4 Quy trình restore

1. Người dùng chọn file qua Storage Access Framework.
2. Đọc và kiểm tra: `format`, `version` hỗ trợ, `schemaVersion` ≤ phiên bản app hiện tại, `checksum`.
3. Kiểm tra toàn vẹn tham chiếu trên bộ nhớ (mọi `pocketId` tồn tại; `type` hợp lệ; `amount` hợp lệ).
4. Hiện tóm tắt: "Sẽ thay thế dữ liệu hiện tại bằng N khoản, M túi (sao lưu lúc …)". Cần xác nhận rõ.
5. **Tạo bản an toàn** dữ liệu hiện tại vào thư mục riêng của app (`pre-restore-<ts>.json`).
6. Trong **một Room transaction**: xóa các bảng, chèn dữ liệu mới (kèm id gốc), áp dụng cài đặt. Lỗi bất kỳ → rollback, dữ liệu cũ nguyên vẹn.
7. Thành công: làm mới widget, lập lại lịch nhắc; giữ bản an toàn 7 ngày; báo kết quả.

### 10.5 Export CSV

Cột: `date` (`yyyy-MM-dd`), `time` (`HH:mm`), `type` (`EXPENSE` | `INCOME` | `ADJUSTMENT`), `amount_vnd` (số nguyên), `pocket`, `note`. Phân cách dấu phẩy, ngoặc kép khi cần, UTF-8 có BOM, CRLF. Chống formula injection (`=`, `+`, `-`, `@` trong `note` thêm dấu nháy đơn phía trước).

---

## 11. Chiến lược kiểm thử và chất lượng

### 11.1 Tháp kiểm thử

- **Unit test JVM (`:domain`)**: nhiều, nhanh; lưới an toàn chính.
- **Test dữ liệu (`:data`)**: Room in-memory, migration test, backup/restore, CSV export.
- **Test ViewModel (`:app`)**: Turbine + fake repository + `TestClock`.
- **Thủ công trên máy thật**: cảm giác bấm phím `+`/`−`, xúc giác, bố cục khoảng trắng màn Nhập, luồng 2 tầng Túi tiền, widget/tile/shortcut, TalkBack.

### 11.2 Danh mục test bắt buộc

| Khu vực | Test bắt buộc |
|---|---|
| `AmountParser` | bảng ở 9.1; chuỗi rỗng; ký tự lạ; vượt trần; chế độ `K`/`D`; `tr`; `000`; số 0; không chấp nhận biểu thức `+`/`−` |
| Số dư túi | thêm/sửa/xóa/điều chỉnh luôn khớp; `ADJUSTMENT` âm và dương; nhiều túi hoàn toàn độc lập không ảnh hưởng chéo |
| Tổng thu/chi theo túi | `ADJUSTMENT` bị loại khỏi Thu/Chi; ranh giới tháng `23:59:59`; tháng 2 năm nhuận; múi giờ `Asia/Ho_Chi_Minh`; đổi múi giờ |
| Nhắc nhở | bỏ qua khi hôm nay đã có `txn`; tăng và reset `consecutiveIgnored`; tạm dừng 3 ngày; dừng hẳn; đổi múi giờ |
| Deeplink | `type=expense`/`income`/lạ; `amount` hợp lệ/sai; `pocket` tồn tại/lưu trữ/không tồn tại; không bao giờ tự lưu |
| Backup/Restore | vòng đi-về giống hệt; file hỏng; sai checksum; sai phiên bản; lỗi giữa chừng → rollback |
| Migration | nâng từ schema cũ sang schema v2.0 an toàn với dữ liệu mẫu (gồm dữ liệu có `categoryId` và `TRANSFER`) |
| Khởi động/lưu | Macrobenchmark: khởi động nguội, thời gian lưu, cuộn 5.000 khoản trong 1 túi |

### 11.3 Ma trận thiết bị thủ công & DoD / CI

- Giữ nguyên chuẩn kiểm thử trên máy thật (Pixel/gần thuần, Samsung, Xiaomi, Oppo/Vivo/Tecno, máy RAM 3–4 GB).
- DoD: review kép với mã chạm tiền, thời gian, backup/restore, migration; không log dữ liệu tài chính; chuỗi nằm trong `strings.xml`.
- CI mỗi PR: `spotlessCheck`, `lintDebug`, `:domain:test`, `:data:testDebugUnitTest`, `:app:testDebugUnitTest`, `assembleDebug`, `:benchmark:compileBenchmarkKotlin`, và kiểm tra merged release manifest không có `INTERNET`.

### 11.6 Audit accessibility

Chạy TalkBack qua J1–J6; kiểm cỡ chữ 200%; kiểm tương phản; kiểm vùng chạm ≥ 48 dp; kiểm phân biệt dấu `−`/`+` không chỉ bằng màu.

---

## 12. Team, quy trình và cách dùng Antigravity

- Giữ nguyên quy trình nhánh ngắn, Conventional Commits, review kỹ mã tiền/thời gian/migration/backup.
- Khi bắt đầu refactor sang v2.0, cần đồng bộ cập nhật `AGENTS.md` để khớp các bất biến mới (bỏ lưới chip danh mục, bỏ `TRANSFER`, bỏ `day_mark`, bỏ tổng kết tuần).

---

## 13. Lộ trình triển khai / Refactor sang v2.0

| Giai đoạn | Mục tiêu | Phạm vi chính | Tiêu chí thoát |
|---|---|---|---|
| **P1 — Domain** | Dọn model & nghiệp vụ lõi | Bỏ `Category*`, `DayMark*`, `MonthlyBudget*`, `WeeklyRecap*`, `Insights*`, `CheckUnusualAmount`, `TransactionType.TRANSFER`; đơn giản hóa `AmountParser` (bỏ biểu thức `+`/`−`), `Transaction`, `PocketSummary` | `:domain:test` xanh 100% |
| **P2 — Data** | Dọn Room, DataStore, Backup, CSV | Migration bỏ `category`, `day_mark`, `categoryId`, `toPocketId`; cập nhật DAO query theo túi; cập nhật Backup v2 & CSV; bỏ seed danh mục | `:data:testDebugUnitTest` + migration test xanh 100% |
| **P3 — Màn Nhập** | Màn Nhập tối giản 2 chạm | Bỏ 3 tab & lưới danh mục & "Không chi gì"; phím `+`/`−` chọn trực tiếp Thu/Chi; bố cục thoáng với số tiền to + dấu `−`/`+` + dòng `Ngày · Túi · Ghi chú`; nút lưu cố định **"Lưu"** | Nhập Chi/Thu, hoàn tác, sửa hoạt động trơn tru |
| **P4 — Túi tiền 2 tầng** | Hợp nhất Lịch sử + Tổng quan + Quản lý túi | Thay bottom bar thành 2 tab (`Nhập`, `Túi tiền`); Tầng 1 danh sách túi + thu/chi tháng + quản lý túi; Tầng 2 chi tiết lịch sử từng túi + tìm kiếm/lọc + Điều chỉnh số dư; xóa `HistoryScreen`, `StatsScreen`, `CategoriesScreen` | Điều hướng 2 tầng mượt; số dư & thu/chi từng túi khớp tuyệt đối |
| **P5 — Cài đặt, Surfaces & Polish** | Dọn các bề mặt phụ & xác minh toàn diện | Thu gọn `SettingsScreen`, Widget Glance, App Shortcuts, Reminder, Deeplink, Dogfood; chạy toàn bộ verification suite + test máy thật | Toàn bộ check xanh; cài kiểm thử trên máy thật đạt J1–J6 |

---

## 14. Rủi ro

| # | Rủi ro | Mức | Giảm thiểu |
|---|---|---|---|
| R1 | Tên "Magic Pocket" xung đột nhãn hiệu/store hoặc liên tưởng Doraemon | Cao | Kiểm tra thương hiệu; tên gom một chỗ; không dùng nhận diện Doraemon |
| R2 | Túi độc lập không có chuyển khoản → người dùng rút tiền mặt ghi `−` ngân hàng & `+` tiền mặt làm tăng ảo thu/chi | Cao | Hiển thị tổng Thu/Chi **riêng theo từng túi** (không cộng dồn toàn hệ thống); đặt nút **Điều chỉnh số dư** ngay 1 chạm trong màn chi tiết túi |
| R3 | Không có danh mục → người dùng muốn biết "ăn uống tốn bao nhiêu" sẽ thấy thiếu | Trung bình | Thống nhất định vị rõ là **Sổ quỹ đa túi siêu nhẹ**; hỗ trợ tìm kiếm nhanh theo **Ghi chú tự do** trong từng túi |
| R4 | Nhầm chiều `−` / `+` hoặc nhầm đơn vị nghìn/đồng khi nhập nhanh | Trung bình | Bắt buộc chọn `+` (xanh lá) hoặc `−` (đỏ dịu) mới bật nút **Lưu**; đổi màu đồng bộ ở phím, số tiền và nút Lưu; reset về trung tính sau mỗi lần Lưu; dòng `= ±25.000 ₫` luôn hiện; có Hoàn tác 1 chạm |
| R5 | Khoảng trống trên màn Nhập trông trống trải/chưa hoàn thiện | Trung bình | Căn tỷ lệ typography lớn, rõ ràng; giữ dòng "khoản vừa lưu" ở trên và dòng `Ngày · Túi · Ghi chú` cân đối phía trên bàn phím; kiểm thực tế trên máy thật |
| R6 | Lỗi migration hoặc restore làm mất dữ liệu | Rất cao | Viết `Migration` chuẩn + `MigrationTestHelper`; bản an toàn trước khi restore; một Room transaction; kiểm tra checksum/tham chiếu |
| R7 | Nhắc nhở không hiện do tối ưu pin theo hãng máy | Trung bình | WorkManager + màn hướng dẫn pin; không hứa đúng từng phút |

---

## 15. Phát hành và vận hành

- Giữ nguyên quy tắc phiên bản (`MAJOR.MINOR.PATCH`), ký release keystore ngoài git, không gỡ cài đè khi phát hành bản vá.
- **Danh sách kiểm tra phát hành**:
  - [ ] Ghi một khoản chi ≤ 2 chạm, khoản thu ≤ 3 chạm trên máy thật
  - [ ] Màn Nhập tối giản không danh mục, không thanh Chi/Thu/Chuyển; nút lưu ở mọi nơi là **"Lưu"**
  - [ ] Tab **Túi tiền** 2 tầng hoạt động đúng: Tầng 1 số dư + thu/chi tháng từng túi; Tầng 2 lịch sử riêng từng túi + tìm kiếm + Điều chỉnh số dư
  - [ ] `ADJUSTMENT` không tính vào tổng Thu/Chi tháng
  - [ ] Backup → Restore chéo máy giống hệt; file hỏng/sai checksum không mất dữ liệu
  - [ ] Khóa app hoạt động và không cản ghi nhanh từ widget/shortcut/tile
  - [ ] Không còn chuỗi hardcode; merged release manifest không có `INTERNET`
  - [ ] Không log dữ liệu tài chính; release build qua R8 ổn định
  - [ ] TalkBack, cỡ chữ 200%, dark mode, giảm chuyển động đạt
  - [ ] Migration test xanh; đạt ngân sách trải nghiệm 2.3

---

## 16. Số liệu và dogfood

- Build debug giữ màn thống kê cục bộ gọn (không gửi đi đâu, không có trong release): số khoản mỗi ngày, tỷ lệ khoản sửa/hoàn tác trong 1 phút, tỷ lệ mở từ widget/shortcut/tile, thời gian từ mở app đến lúc bấm Lưu.
- Câu hỏi đánh giá khi dogfood v2.0:
  1. Tốc độ ghi 2 chạm và phím `+`/`−` chọn Thu/Chi có gây bấm nhầm không?
  2. Màn Nhập tối giản nhiều khoảng trắng có dễ chịu trên máy thật không?
  3. Mô hình Túi tiền 2 tầng (bấm vào túi xem lịch sử) có đủ nhanh để tra cứu khoản cũ không?
  4. Việc bỏ chuyển khoản giữa các túi có gây bất tiện đáng kể khi rút/nạp tiền mặt không?

---

## 17. Nhật ký quyết định và câu hỏi mở

### 17.1 Quyết định đã chốt

| ID | Quyết định | Lý do |
|---|---|---|
| D-001 | 3 module Gradle (`:domain` JVM, `:data`, `:app`) + `:benchmark` | Ranh giới trình biên dịch bảo vệ; test nhanh |
| D-002 | DI thủ công, không Hilt | Giảm thời gian build và khởi động |
| D-003 | id `Long`, xóa thật, hoàn tác bằng chèn lại | Gọn, không đồng bộ nên không cần UUID/soft delete |
| D-004 | Không SDK analytics/crash/quảng cáo, không quyền `INTERNET` | Riêng tư tuyệt đối |
| D-005 | Không mã hóa DB riêng (dựa vào mã hóa OS) | Giảm độ phức tạp và dung lượng APK |
| D-006 | `allowBackup=false`, backup chủ động ra file JSON | Tránh dữ liệu tài chính lên đám mây ngoài ý muốn |
| D-008 | Kênh phát hành v1/v2: APK/AAB ký, Play là tùy chọn | Giảm gánh nặng chính sách ban đầu |
| D-010 | Ví/tài khoản gọi là **"Túi"** / **"Túi tiền"** | Nhất quán ẩn dụ Magic Pocket |
| D-012 | Backup JSON chữ thường có checksum; mã hóa mật khẩu là P2 | Giảm rủi ro mất dữ liệu do quên mật khẩu |
| **D-013** | **Hợp nhất Chi/Thu/Chuyển thành 1 luồng giao dịch `+/−`, bỏ `TRANSFER`** | Cắt bỏ hoàn toàn 3 tab rườm rà trên màn Nhập; các túi hoạt động độc lập với nhau |
| **D-014** | **Bỏ phép tính nhanh (`25+15`); phím `+` (xanh lá) / `−` (đỏ dịu) chọn trực tiếp Thu/Chi, không có dấu mặc định (trung tính) và reset về trung tính sau mỗi lần Lưu** | Triệt tiêu lỗi ghi nhầm chiều tiền; bấm `+`/`−` trước hay sau khi gõ số đều đặt/đổi dấu ngay; màu xanh/đỏ đồng bộ ở phím, số tiền và nút Lưu |
| **D-015** | **Loại bỏ hoàn toàn khái niệm Danh mục khỏi toàn app; chỉ giữ Ghi chú tự do** | Triệt tiêu ma sát phân loại khi nhập và bảo trì danh mục; ghi chú chỉ để gợi nhớ ngữ cảnh, không thống kê |
| **D-016** | **Hợp nhất Lịch sử + Tổng quan + Quản lý túi thành 1 tab "Túi tiền" 2 tầng; cắt bỏ Ngân sách tháng, "Không chi gì", Lịch ngày đã ghi, Tổng kết tuần & Insights** | Biến app thành sổ quỹ đa túi siêu nhẹ chỉ còn 2 tab chính (`Nhập`, `Túi tiền`) |
| **D-017** | **Nút lưu cố định nhãn `"Lưu"` trên mọi màn hình và hộp thoại** | Thống nhất ngôn ngữ giao diện, không thay đổi chữ động gây rối mắt |

*(Các quyết định cũ D-007 về lưới chip cố định và D-011 về "Không chi gì"/lịch ngày đã ghi được thay thế bởi D-015 và D-016.)*

### 17.2 Câu hỏi mở

| Câu hỏi | Mặc định hiện tại |
|---|---|
| Tên cuối cùng sau khi kiểm tra nhãn hiệu? | Magic Pocket |
| Có cần hiển thị tổng số dư cộng gộp tất cả túi ở đầu Tầng 1 tab Túi tiền không? | Có 1 dòng gọn "Tổng các túi" ở đầu danh sách, còn Thu/Chi chỉ hiện riêng trong từng túi |

---

## 18. Phụ lục

### 18.1 Dữ liệu seed

Duy nhất 1 túi: **"Tiền mặt"** (`CASH`, `initialBalance = 0`). *(Không seed danh mục.)*

### 18.2 Bộ chuỗi mẫu (copy deck rút gọn)

| Chỗ | Chuỗi |
|---|---|
| Ô giữ chỗ lần đầu | "Gõ 25 = 25.000 ₫" |
| Dòng khi chưa ghi hôm nay | "Hôm nay chưa có khoản nào" |
| Nút lưu ở mọi màn hình | "Lưu" |
| Lưu lỗi | "Chưa lưu được. Thử lại" |
| Thông báo nhắc | "Hôm nay chưa ghi khoản nào. Ghi nhanh nhé?" |
| Nút thông báo | "Ghi nhanh" |
| Tạm dừng nhắc | "Mình đã tạm dừng nhắc. Bật lại ở Cài đặt." |
| Điều chỉnh số dư | "Số dư thực tế của túi {tên} là bao nhiêu?" → "Chênh lệch: {±x}" |
| Cảnh báo backup | "File chứa dữ liệu tài chính dạng chữ thường. Hãy lưu ở nơi riêng tư." |
| Trạng thái rỗng lịch sử túi | "Túi này chưa có khoản nào." |

### 18.3 Thuật ngữ

| Thuật ngữ | Nghĩa |
|---|---|
| Túi / Túi tiền | ví/tài khoản độc lập (`pocket`) |
| Khoản | giao dịch thu/chi/điều chỉnh (`txn`) |
| Ghi nhanh | vòng lặp nhập → Lưu → nhập tiếp |
| Điều chỉnh số dư | giao dịch `ADJUSTMENT` làm khớp số dư túi với tiền thật |
| RC | release candidate (bản ứng viên phát hành) |

### 18.4 Nguồn tham chiếu

- Google, hướng dẫn đo hiệu năng và thời gian khởi động (< 500 ms): developer.android.com/studio/profile/measuring-performance
- Google Design, Material 3 Expressive: design.google/library/expressive-material-design-google-research
- Android, nguyên tắc thiết kế xúc giác: source.android.com/docs/core/interaction/haptics/haptics-ux-design
- Antigravity docs (rules, skills, Planning mode, Artifact Review): antigravity.google/docs
