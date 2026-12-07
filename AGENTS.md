# Magic Pocket v2.0 — sổ chi tiêu cá nhân (Android, offline, riêng tư)

Trả lời bằng tiếng Việt. Code và commit message bằng tiếng Anh. Chuỗi hiển thị nằm trong `strings.xml`.
Nguồn sự thật: `@magic-pocket-plan.md` (v2.0). Không làm ngoài story được giao nếu chưa hỏi.

## Nguyên tắc trải nghiệm
- Vòng lặp "nhập -> lưu -> nhập tiếp" quan trọng hơn mọi tính năng khác. Trạng thái khởi tạo và sau khi Lưu là trung tính (`selectedType = null`); bắt buộc chọn `+` (Thu) hoặc `−` (Chi) mới bật nút `"Lưu"`. Không thêm hộp thoại xác nhận, màn trung gian hay thao tác nặng vào vòng lặp đó.
- Hiệu ứng và xúc giác không được chặn việc gõ tiếp. Tôn trọng cài đặt giảm chuyển động và rung của hệ thống. Xúc giác dùng hằng số có sẵn của hệ thống, tiết chế. Âm thanh mặc định tắt.
- Phạm vi tối giản v2.0: không danh mục, không ngân sách/cảnh báo ngưỡng, không "Không chi gì" (`day_mark`), không tổng kết tuần/insights.
- Không streak bị reset, không huy hiệu/điểm, không câu chữ gây tội lỗi. Tối đa 1 thông báo nhắc mỗi ngày; bị bỏ qua thì thưa dần rồi dừng.
- Mọi lối thêm giao dịch đi qua `AddTransaction`. Deeplink chỉ điền sẵn, không bao giờ tự lưu.

## Kiến trúc
- 3 module chính: `:domain` (Kotlin/JVM thuần), `:data` (Room, DataStore, backup), `:app` (Compose, DI thủ công, widget...) và `:benchmark` (Macrobenchmark).
- Điều hướng 2 tab (`Nhập` và `Túi tiền`, tab `Túi tiền` gồm 2 tầng danh sách túi & chi tiết túi). Feature packages trong `:app` (`entry`, `pockets`, `settings`) không import lẫn nhau. MVVM + UiState/Event/Effect.
- Không Hilt. Không thư viện ngoài danh sách trong plan khi chưa hỏi. Không SDK analytics/quảng cáo. Không quyền `INTERNET`.

## Bất biến
- Tiền là `Long` (đồng), qua `Money`. Không `Float`/`Double` cho tiền. Bàn phím không tính biểu thức (`25+15`).
- Thời gian lưu epoch millis; tính ngày/tháng theo múi giờ hệ thống; truyền `AppClock` vào logic để test.
- Số dư túi tính bằng query, không lưu cứng. `TransactionType` chỉ gồm `EXPENSE`, `INCOME`, `ADJUSTMENT` (đã bỏ `TRANSFER`). `ADJUSTMENT` không tính vào tổng thu/chi tháng.
- Một ngày "đã ghi" nếu có ít nhất 1 giao dịch trong bảng `txn`.
- Room: `exportSchema = true`, mọi đổi schema có `Migration` + migration test; không `fallbackToDestructiveMigration`.
- Không log số tiền, ghi chú, tên túi ở release.
- Tra bản stable mới nhất của thư viện từ nguồn chính thức trước khi khai báo version.

## Cách làm việc
- Xong thì chạy: `spotlessCheck`, `lintDebug`, `:domain:test`, `:data:testDebugUnitTest`, `:app:testDebugUnitTest`, `assembleDebug`, `:benchmark:compileBenchmarkKotlin` và báo kết quả thật. Test đỏ thì sửa code, không sửa test cho khớp.
- Phần không tự kiểm được (máy thật, cảm giác bấm, xúc giác, widget, TalkBack) phải nói rõ là việc con người kiểm.
