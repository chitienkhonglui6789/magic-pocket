# Magic Pocket — sổ chi tiêu cá nhân (Android, offline, riêng tư)

Trả lời bằng tiếng Việt. Code và commit message bằng tiếng Anh. Chuỗi hiển thị nằm trong `strings.xml`.
Nguồn sự thật: `@magic-pocket-plan.md`. Không làm ngoài story được giao nếu chưa hỏi.

## Nguyên tắc trải nghiệm
- Vòng lặp "nhập -> lưu -> nhập tiếp" quan trọng hơn mọi tính năng khác. Không thêm hộp thoại xác nhận, màn trung gian hay thao tác nặng vào vòng lặp đó.
- Hiệu ứng và xúc giác không được chặn việc gõ tiếp. Tôn trọng cài đặt giảm chuyển động và rung của hệ thống. Xúc giác dùng hằng số có sẵn của hệ thống, tiết chế. Âm thanh mặc định tắt.
- Lưới chip danh mục giữ vị trí cố định khi đang gõ; gợi ý chỉ tô sáng.
- Không streak bị reset, không huy hiệu/điểm, không câu chữ gây tội lỗi. Tối đa 1 thông báo nhắc mỗi ngày và 1 tổng kết mỗi tuần; bị bỏ qua thì thưa dần rồi dừng.
- Mọi lối thêm giao dịch đi qua `AddTransaction`. Deeplink chỉ điền sẵn, không bao giờ tự lưu.

## Kiến trúc
- 3 module chính: `:domain` (Kotlin/JVM thuần), `:data` (Room, DataStore, backup), `:app` (Compose, DI thủ công, widget...) và `:benchmark` (Macrobenchmark).
- Feature là package trong `:app`, không import lẫn nhau. MVVM + UiState/Event/Effect.
- Không Hilt. Không thư viện ngoài danh sách trong plan khi chưa hỏi. Không SDK analytics/quảng cáo. Không quyền `INTERNET`.

## Bất biến
- Tiền là `Long` (đồng), qua `Money`. Không `Float`/`Double` cho tiền.
- Thời gian lưu epoch millis; tính ngày/tuần/tháng theo múi giờ hệ thống; truyền `Clock` vào logic để test.
- Số dư túi tính bằng query, không lưu cứng. `TRANSFER` và `ADJUSTMENT` không tính vào thu/chi.
- Một ngày "đã ghi" nếu có giao dịch hoặc `day_mark`.
- Room: `exportSchema = true`, mọi đổi schema có `Migration` + migration test; không `fallbackToDestructiveMigration`.
- Không log số tiền, ghi chú, tên túi ở release.
- Tra bản stable mới nhất của thư viện từ nguồn chính thức trước khi khai báo version.

## Cách làm việc
- Xong thì chạy: `spotlessCheck`, `lintDebug`, `:domain:test`, `:data:testDebugUnitTest`, `:app:testDebugUnitTest`, `assembleDebug`, `:benchmark:compileBenchmarkKotlin` và báo kết quả thật. Test đỏ thì sửa code, không sửa test cho khớp.
- Phần không tự kiểm được (máy thật, cảm giác bấm, xúc giác, widget, TalkBack) phải nói rõ là việc con người kiểm.
