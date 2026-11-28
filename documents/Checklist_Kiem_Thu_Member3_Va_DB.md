# Checklist Kiểm thử – Thành viên 3 (Utilities, Navigation, Chatbot) & Database SQLite 14 Bảng

## 1. Kiến trúc Database SQLite 14 Bảng (`BankingDatabaseHelper`)
Ứng dụng tự động khởi tạo file `banking_app.db` khi chạy qua `BankingApplication`, đồng bộ **14/14 bảng** trong `ERD_Unified.drawio`:
* **Member 1:** `users`, `accounts`, `saving_rates`, `saving_details`, `mortgage_details`
* **Member 2:** `ekyc_verifications`, `security_audit_logs`, `transactions`, `otp_challenges`
* **Member 3:** `utility_services`, `utility_orders`, `bank_branches`, `chatbot_sessions`, `chat_messages`

---

## 2. Kịch bản Kiểm thử trên Android Studio (Đăng nhập `customer` / `123456`)

| Mã | Trường hợp | Thao tác kiểm thử | Kết quả mong đợi | Trạng thái |
|---|---|---|---|---|
| **TC-M3-01** | Tra cứu & Thanh toán Điện/Nước | Ở Customer Dashboard → chọn **7. Tiện ích** → chọn tab **Điện** (`PE010012345`) → **Tra cứu** → **Thanh toán** → Xác thực OTP | Hiện nợ `845,000 VNĐ`; sau OTP thành công số dư Checking giảm `845,000 VNĐ` và đơn `ORD-...` hiện trạng thái `PAID` | [ ] |
| **TC-M3-02** | Nạp tiền Điện thoại & Nhận diện mạng | Chọn tab **Nạp ĐT** → nhập `0981234567` → bấm **Nhận diện mạng** → chọn `100,000 VNĐ` → Thanh toán | Nhận diện đúng *Viettel*; trừ tiền và lưu đơn `PAID` sau khi xác thực OTP | [ ] |
| **TC-M3-03** | Đặt Vé máy bay / Phim / Khách sạn / E-Commerce (kèm Biometric) | Chọn tab **Máy bay** → chọn gói **Thương gia (12,500,000 VNĐ • Biometric)** → Thanh toán | Bắt buộc qua **Sinh trắc học** trước rồi mới tới **OTP**; nếu từ chối Sinh trắc học đơn chuyển `FAILED` và số dư không đổi | [ ] |
| **TC-M3-04** | Bản đồ Chi nhánh & Đường đi bộ ngắn nhất | Chọn **8. Bản đồ Chi nhánh** → cho phép quyền vị trí (hoặc từ chối để dùng vị trí TDTU Q7; nếu GPS Emulator ở ngoài TP.HCM app tự fallback về TDTU Q7) → bấm **Đi bộ gần nhất** | Bản đồ `osmdroid` vẽ các marker chi nhánh/ATM, vẽ đường `Polyline` đi bộ tới *PGD Nguyễn Hữu Thọ* kèm khoảng cách (m) và thời gian đi bộ (phút) | [ ] |
| **TC-M3-05** | AI Chatbot & Action Deep Link | Chọn **9. Trợ lý AI Chatbot** → bấm chip `Giao dịch tháng`, `Số dư & Lãi suất`, `Chi nhánh gần nhất`, `Thanh toán điện` | Bot trả lời bằng **dữ liệu thật** (số dư, số giao dịch, tên chi nhánh gần nhất) và bấm nút CTA mở thẳng màn hình tương ứng | [ ] |
| **TC-DB-01** | Kiểm chứng lưu bền vững SQLite 14 bảng | Thực hiện 1 giao dịch chuyển tiền hoặc nạp tiền điện thoại, sửa Profile hoặc cập nhật lãi suất Saving → **Tắt hẳn app (Force Stop / Swipe close)** rồi mở lại | Toàn bộ số dư mới, tên Profile mới, lãi suất mới, đơn tiện ích `PAID`, lịch sử giao dịch, Audit Log và lịch sử Chat **vẫn còn nguyên** | [ ] |
| **TC-DB-02** | Kiểm chứng Reset Demo | Bấm nút **Khôi phục dữ liệu mẫu (Reset Demo)** ở Dashboard | Toàn bộ 14 bảng trong SQLite được làm sạch và nạp lại bộ dữ liệu mẫu ban đầu | [ ] |
