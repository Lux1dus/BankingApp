# Checklist Kiểm thử Tổng hợp (End-to-End) — BankingApp (`develop`)

Tài liệu này gom toàn bộ các kịch bản kiểm thử thủ công cốt lõi trên Android Studio / Emulator / Thiết bị thật cho **cả 3 thành viên (M1 + M2 + M3) và Database SQLite 14 bảng** theo đúng luồng tích hợp mới nhất trên nhánh `develop`.

---

## Phần 0: Thông tin Tài khoản Demo, Database & Lưu ý nhanh

### 1. Tài khoản Demo mặc định
| Vai trò | Username | Mật khẩu | Trạng thái & Dữ liệu mẫu |
|---|---|---|---|
| **Khách hàng chính** | `customer` | `123456` | `ACTIVE` — *Nguyễn Văn An*: Checking `1001000123456` (`50,000,000 VNĐ`), Saving `1002000654321` (`120,000,000 VNĐ`, `6.5%/năm`), Mortgage `1003000777888` (`850,000,000 VNĐ`), eKYC `PENDING` (`#1`) |
| **Khách hàng 2** | `tranthibinh` | `123456` | `ACTIVE` — *Trần Thị Bình*: Checking `1001000999888` (`15,000,000 VNĐ`), eKYC `PENDING` (`#1`) |
| **Khách hàng bị khóa** | `lehoangcuong` | `123456` | `LOCKED` — Dùng kiểm thử chặn đăng nhập & Checking `[FROZEN]` (`1001000444555`, `5,000,000 VNĐ`) |
| **Bank Officer** | `officer` | `123456` | `ACTIVE` — *Lê Thu Hà*: Quản trị Khách hàng, Lãi suất Tiết kiệm, Duyệt eKYC, Nhật ký Bảo mật & Giám sát Giao dịch |

### 2. Kiến trúc SQLite 14 bảng (`banking_app.db` — khởi tạo qua `BankingApplication`)
- **Member 1:** `users`, `accounts`, `saving_rates`, `saving_details`, `mortgage_details`
- **Member 2:** `ekyc_verifications`, `security_audit_logs`, `transactions`, `otp_challenges`
- **Member 3:** `utility_services`, `utility_orders`, `bank_branches`, `chatbot_sessions`, `chat_messages`

### 3. Lưu ý khi test trên Emulator / Máy thật
- **OTP 2FA:** Mã OTP 6 số hiển thị trực tiếp trên banner `[SMS Demo]` (hiệu lực `120s`, tối đa `3` lần nhập sai). Có nút **Điền OTP**, **Giả lập Hết hạn**, **Test replay `ALREADY_USED`**.
- **Sinh trắc học (`>= 10,000,000 VNĐ`):** Nếu Emulator chưa cài vân tay, dùng nút **Giả lập Sinh trắc học ĐẠT / THẤT BẠI** trên Bước 2/3.
- **Vị trí GPS Bản đồ (`osmdroid`):** Nếu Emulator để GPS mặc định ở Mỹ (ngoài bán kính 50km quanh TP.HCM), ứng dụng tự fallback về **TDTU Quận 7** (`10.7326, 106.6997`) kèm thông báo rõ ràng.

---

## Khối 1: Đăng nhập, Dashboard, Profile & Quản lý Tài khoản (Member 1 — Customer)

| Mã | Màn hình / Quy trình | Thao tác kiểm thử chi tiết | Kết quả mong đợi | Đạt |
|---|---|---|---|---|
| **E2E-01** | Đăng nhập hợp lệ & Khóa / Sai mật khẩu | 1. Mở app (`LoginActivity`), thử nhập `customer` / `sai123`.<br>2. Nhập `lehoangcuong` / `123456`.<br>3. Đăng nhập `customer` / `123456`. | 1–2 bị chặn với *"Sai tên đăng nhập hoặc mật khẩu"*, không vào Dashboard (lát sau kiểm tra ở Audit Log thấy `LOGIN_FAILED`).<br>3. Vào `CustomerDashboardActivity`, hiện đủ số dư Checking, Saving (`6.5%/năm \| +650,000 VNĐ/tháng`), Mortgage, eKYC badge `PENDING` và dòng `SQLite 14 bảng: Đã kết nối`. | [ ] |
| **E2E-02** | Xem & Sửa Hồ sơ Cá nhân + Đổi mật khẩu | 1. Chọn **2. Hồ sơ Cá nhân** → đổi Họ tên thành `Nguyễn Văn An Pro`, đổi SĐT → **Lưu thay đổi**.<br>2. Ở khung **Đổi mật khẩu**: thử nhập sai mật khẩu hiện tại, rồi nhập đúng `123456` → `matkhaumoi` → **Cập nhật mật khẩu**.<br>3. Đăng xuất thử đăng nhập lại bằng mật khẩu cũ (bị chặn) và mật khẩu mới (thành công). | Dashboard hiện `Xin chào, Nguyễn Văn An Pro`; tên `ownerName` đồng bộ; đổi mật khẩu thành công ghi Audit Log `PASSWORD_CHANGED` và đăng nhập lại bằng mật khẩu mới OK. *(Reset Demo sau khi test để về `123456`)*. | [ ] |
| **E2E-03** | Quản lý Tài khoản & Lọc Checking / Saving / Mortgage | 1. Chọn **1. Quản lý Tài khoản**.<br>2. Lần lượt bấm các tab `Tất cả`, `Checking`, `Saving`, `Mortgage`. | Tab chọn tô đậm nền xanh/teal; thẻ Saving hiện lãi suất `6.5%/năm` và lời `+650,000 VNĐ/tháng`; thẻ Mortgage hiện dư nợ `850,000,000 VNĐ`, kỳ hạn `120` tháng, tiền trả theo **Tháng** và **2 Tuần**. | [ ] |
| **E2E-04** | Đổi kỳ hạn & Thanh toán 1 kỳ trả góp Mortgage | 1. Ở thẻ **Mortgage** → bấm **Đổi sang lịch trả Mỗi 2 Tuần (Bi-Weekly)**, rồi đổi lại **Monthly**.<br>2. Bấm **Thanh toán 1 kỳ từ TK Checking** → Xác nhận. | Huy hiệu *"Kỳ thanh toán hiện hành"* đổi mượt giữa Monthly và Bi-Weekly; sau khi trả 1 kỳ, Checking bị trừ đúng số tiền kỳ, dư nợ Mortgage giảm tương ứng và ghi `MORTGAGE_INSTALLMENT_PAID`. | [ ] |

---

## Khối 2: Nghiệp vụ Quản trị Bank Officer & Cô lập đa Khách hàng (Member 1 — Officer)

| Mã | Màn hình / Quy trình | Thao tác kiểm thử chi tiết | Kết quả mong đợi | Đạt |
|---|---|---|---|---|
| **E2E-05** | Officer Tạo khách hàng mới & Cô lập dữ liệu đa user | 1. Đăng xuất `customer`, đăng nhập `officer` / `123456` → vào **1. Quản lý Khách hàng**.<br>2. Bấm **+ Tạo Khách hàng mới** (vd `khachmoi` / `123456`, tên *Phạm Minh Khôi*, Checking `15,000,000`).<br>3. Đăng xuất và đăng nhập bằng `khachmoi` / `123456`.<br>4. Kiểm tra Dashboard, mở **5. Lịch sử Giao dịch** và **6. eKYC**. | • `khachmoi` đăng nhập được, thấy đúng Checking `15,000,000 VNĐ`.<br>• **Lịch sử Giao dịch** của `khachmoi` **trống hoàn toàn** (không lộ giao dịch của `Nguyễn Văn An`).<br>• Màn hình **eKYC** tự điền đúng tên *Phạm Minh Khôi*, không dính CCCD/địa chỉ của An. | [ ] |
| **E2E-06** | Officer Sửa / Khóa User, Khóa/Mở TK & Mở thêm TK Saving (theo kỳ hạn) / Mortgage | 1. Đăng nhập lại `officer` → **1. Quản lý Khách hàng**.<br>2. Trên thẻ `khachmoi`, bấm **+ Mở TK**, chọn `SAVING` → chọn kỳ hạn (vd `24 tháng — 7.0%/năm`), sau đó mở thêm `MORTGAGE` nhập `0`.<br>3. Bấm **Khóa/Mở TK** → đổi tài khoản Checking của `khachmoi` sang `FROZEN` (rồi đổi lại `ACTIVE`).<br>4. Bấm **Sửa** đổi SĐT hoặc gạt khóa/mở `LOCKED` user. | • Khi chọn `SAVING`, hộp chọn kỳ hạn 3/6/12/24 tháng tự hiện ra và áp đúng lãi suất; mở `MORTGAGE` với `0` tự đồng bộ cả số dư và dư nợ thành `500,000,000 VNĐ`.<br>• Khi Checking ở `FROZEN`, `khachmoi` không thể rút/chuyển tiền; mở lại `ACTIVE` thì giao dịch bình thường.<br>• Thẻ khách hàng & Audit Log (`ACCOUNT_STATUS_UPDATED`) cập nhật tức thì. | [ ] |
| **E2E-07** | Officer Cập nhật Lãi suất Tiết kiệm | 1. Ở `OfficerDashboardActivity` → chọn **2. Cập nhật Lãi suất Tiết kiệm**.<br>2. Sửa kỳ hạn **12 tháng** (`RATE_12M`) từ `6.5` thành `7.5` → Lưu.<br>3. Đăng nhập lại `customer` → kiểm tra Saving. | Officer thấy `7.5% / năm`; Customer thấy lợi nhuận Saving (`120,000,000 VNĐ`) tự động tăng từ `650,000` lên `750,000 VNĐ/tháng`; ghi Audit Log `SAVING_RATE_UPDATED`. | [ ] |

---

## Khối 3: Quy trình Định danh eKYC 2 chiều (Customer ↔ Bank Officer)

| Mã | Màn hình / Quy trình | Thao tác kiểm thử chi tiết | Kết quả mong đợi | Đạt |
|---|---|---|---|---|
| **E2E-08** | Chặn gửi trùng eKYC khi `PENDING` | Đăng nhập `customer` → chọn **6. Xác thực Định danh eKYC** (đang `PENDING`). | Form nhập & nút gửi bị khóa với dòng *"Đang chờ Bank Officer duyệt (Không thể tạo thêm)"*. | [ ] |
| **E2E-09** | Officer Từ chối eKYC (`REJECTED`) & Chặn GD `>= 10M` | 1. Đăng nhập `officer` → **3. Duyệt hồ sơ eKYC** → bấm **Từ chối (Reject)** trên hồ sơ của `Nguyễn Văn An` (nhập lý do *"Ảnh CCCD bị mờ"*).<br>2. Đăng nhập lại `customer`, thử chuyển tiền `15,000,000 VNĐ`. | • Bên Officer: trạng thái thành `REJECTED`, 2 nút Duyệt/Từ chối biến mất.<br>• Bên Customer: chuyển khoản `>= 10,000,000 VNĐ` bị chặn với thông báo hồ sơ eKYC đã bị từ chối. | [ ] |
| **E2E-10** | Customer gửi lại `Lần #2` & Officer Duyệt (`APPROVED`) | 1. Ở `customer` → vào **6. eKYC** → cập nhật ảnh mẫu/chụp mới → bấm **Gửi lại hồ sơ eKYC (Lần #2)**.<br>2. Đăng nhập `officer` → **3. Duyệt hồ sơ eKYC** → bấm **Duyệt (Approve)**.<br>3. Đăng nhập lại `customer` → kiểm tra badge & màn eKYC. | • Officer thấy hồ sơ quay lại `PENDING` (`Lần gửi: #2`) và hiện lại 2 nút Duyệt/Từ chối.<br>• Sau khi Duyệt: badge bên Customer chuyển xanh `eKYC: APPROVED` và form eKYC khóa vĩnh viễn *"Đã định danh eKYC thành công"*. | [ ] |

---

## Khối 4: Giao dịch Cốt lõi, Xác thực 3 bước, Hoàn tiền & Audit Log (Member 2)

| Mã | Màn hình / Quy trình | Thao tác kiểm thử chi tiết | Kết quả mong đợi | Đạt |
|---|---|---|---|---|
| **E2E-11** | Validation biên Nạp / Rút / Chuyển | 1. Vào **3. Nạp & Rút tiền**: thử `0 VNĐ` → tab Rút tiền thử `200,000,000` → chọn TK `[FROZEN]` (`1001000444555`).<br>2. Vào **4. Chuyển tiền**: thử mẫu `TK Khóa (444555)`, `Không tồn tại (999999)`, `-50,000`, `80,000,000`. | Mọi ca sai bị chặn ngay trên form với banner lỗi tiếng Việt rõ ràng; số dư giữ nguyên; ghi `TX_VALIDATION_FAILED` trong Audit Log. | [ ] |
| **E2E-12** | Nạp tiền Sandbox vào Checking & Saving | 1. Vào **3. Nạp & Rút tiền** → nạp `500,000 VNĐ` vào Checking qua `VNPay Sandbox` → **Bước 1/2** xác nhận → **Bước 2/2** bấm **Điền OTP** → **Xác nhận OTP**.<br>2. Tiếp tục nạp `12,000,000 VNĐ` vào Saving (`1002000654321`) (qua Biometric + OTP). | • Checking tăng `500,000 VNĐ`.<br>• Saving tăng lên `132,000,000 VNĐ` và lợi nhuận tháng ở **Quản lý Tài khoản** tự tăng tương ứng. | [ ] |
| **E2E-13** | Chuyển tiền Nội bộ & Liên ngân hàng (`>= 10M` Biometric) | 1. Vào **4. Chuyển tiền** → tab **Cùng ngân hàng** → chuyển `1,000,000` cho *Trần Thị Bình* (`1001000999888`) qua OTP.<br>2. Tab **Liên ngân hàng** → mẫu VCB (`PHAM MINH TUAN`) → `15,000,000 (Cao - Biometric)` → **Test Fail** (bấm Giả lập Sinh trắc học THẤT BẠI), sau đó **Test Pass** (Giả lập ĐẠT → OTP). | • Internal: Checking trừ `1M`, `tranthibinh` cộng `1M` (có thể đăng nhập `tranthibinh` xem Lịch sử hiện dấu `+1,000,000 VNĐ`).<br>• External Fail: biên lai `FAILED`, số dư không đổi.<br>• External Pass: biên lai `COMPLETED` kèm `OTP 2FA: Đã xác thực \| Sinh trắc học: Đã xác thực`, trừ đúng `15M`. | [ ] |
| **E2E-14** | Ca biên OTP (Sai 3 lần, Hết hạn 120s, Replay, Back hệ thống) | Tại màn hình xác nhận OTP (`TransactionConfirmActivity`):<br>1. Bấm **Giả lập Hết hạn** → Xác nhận OTP.<br>2. Bấm **Test Replay (`ALREADY_USED`)**.<br>3. Bấm **Gửi lại OTP mới** → nhập sai `111111` 3 lần.<br>4. Tạo 1 GD khác, đến Bước 1 hoặc Bước OTP rồi bấm **nút Back của Android**. | 1. Báo *"Mã OTP đã hết hạn (quá 120 giây)"*.<br>2. Báo *"Mã OTP này đã được sử dụng"*.<br>3. Lần 3 chuyển thẳng sang Biên lai `FAILED`.<br>4. Bấm Back hệ thống chuyển GD sang `CANCELLED`/`FAILED` cleanly (không treo `PENDING`), ghi `TX_CANCELLED`/`TX_COMMIT_FAILED`. | [ ] |
| **E2E-15** | Điều hướng Back từ Biên lai & Hoàn tiền (Refund) | 1. Trên màn hình Biên lai (`TransactionResultActivity`), thử bấm mũi tên Back (hoặc **Xem Lịch sử** rồi bấm Back).<br>2. Trong **5. Lịch sử Giao dịch**, bấm các tab lọc `TK Checking`, `TK Saving`, `Thành công`, `Thất bại / Hoàn tiền`, rồi bấm **Hoàn tiền Demo (Refund)** trên 1 giao dịch. | • Bấm Back từ Biên lai / Lịch sử sau kết quả luôn quay thẳng về `CustomerDashboardActivity`, không quay nhầm lại form nhập tiền.<br>• Sau Refund: GD gốc thành `REFUNDED`, sinh GD `RFD-...`, số dư hoàn lại đúng số tiền và hiện đúng dấu `+` / `-` theo chiều tiền. | [ ] |
| **E2E-16** | Nhật ký Bảo mật không lộ bí mật (`[REDACTED]`) | Đăng nhập `officer` → vào **4. Nhật ký Bảo mật** → bấm lọc `All`, `eKYC`, `OTP/Bio`, `Giao dịch` → bấm **Test ghi Log nhạy cảm**. | Mọi bản ghi hiển thị `password=[REDACTED] otp=[REDACTED] secret=[REDACTED]`, tuyệt đối không lộ mã OTP thật đã phát sinh; `actorId` ghi đúng ID của Officer đang thao tác. | [ ] |

---

## Khối 5: Tiện ích, Bản đồ `osmdroid` & AI Chatbot Deep Link (Member 3)

| Mã | Màn hình / Quy trình | Thao tác kiểm thử chi tiết | Kết quả mong đợi | Đạt |
|---|---|---|---|---|
| **E2E-17** | Thanh toán Hóa đơn Điện / Nước | Ở `customer` → chọn **7. Tiện ích** → tab **Điện** (`PE010012345`) → **Tra cứu nợ** → **Thanh toán** → qua OTP. | Hiện nợ `845,000 VNĐ`; sau OTP thành công Checking trừ `845,000 VNĐ`, danh sách đơn bên dưới hiện `ORD-...` trạng thái **`PAID`**. | [ ] |
| **E2E-18** | Nạp ĐT nhận diện mạng & Đặt vé `>= 10M` (Biometric) | 1. Tab **Nạp ĐT**: nhập SĐT sai `123` → bấm Thanh toán (kiểm tra chặn) → nhập `0981234567` → bấm **Nhận diện mạng** → chọn chip `100,000 VNĐ` → Thanh toán qua OTP.<br>2. Tab **Máy bay**: chọn **Thương gia (`12,500,000 VNĐ`)** → Thanh toán → thử từ chối Biometric. | 1. Chặn SĐT sai; `0981234567` nhận diện *Viettel*; chọn chip vẫn giữ *Viettel* trong ghi chú; sau OTP đơn thành `PAID`.<br>2. Vé `12.5M` bắt buộc Biometric → từ chối Biometric làm đơn chuyển **`FAILED`** và số dư giữ nguyên. | [ ] |
| **E2E-19** | Bản đồ Chi nhánh `osmdroid`, Lọc Chi nhánh/ATM & Tuyến đi bộ OSRM | Chọn **8. Bản đồ Chi nhánh** → bấm các nút lọc `Tất cả`, `Chi nhánh / PGD`, `Trạm ATM` → bấm **Đi bộ gần nhất**. | • Nút lọc lọc đúng danh sách & marker Chi nhánh / ATM.<br>• Bản đồ `osmdroid` vẽ `Polyline` bám đường phố thực tế OSRM (khi có mạng) hoặc đường dự phòng khi offline tới *PGD Nguyễn Hữu Thọ* (cách ~230m) kèm khoảng cách & số phút đi bộ. | [ ] |
| **E2E-20** | AI Chatbot phân biệt Intent & mở Deep Link | Chọn **9. Trợ lý AI Chatbot**:<br>1. Bấm lần lượt các chip `Thanh toán điện`, `Giao dịch tháng`, `Số dư & Lãi suất`, `Chi nhánh gần nhất`.<br>2. Gõ tay lần lượt: `"Nạp tiền vào tài khoản"`, `"Rút tiền"`, `"Tìm cây ATM rút tiền gần nhất"`, `"Sửa hồ sơ cá nhân"`, `"Lãi suất 12 tháng"`.<br>3. Bấm nút CTA điều hướng trên tin nhắn Bot. | • Câu trả lời hiển thị **dữ liệu thật** (gồm Checking, Saving, Mortgage, số GD, chi nhánh gần nhất).<br>• `"Nạp tiền vào tài khoản"` & `"Rút tiền"` mở đúng **Nạp/Rút tiền**; `"Tìm cây ATM rút tiền gần nhất"` mở **Bản đồ Chi nhánh**; `"Sửa hồ sơ cá nhân"` mở **Hồ sơ Cá nhân**; `"Lãi suất 12 tháng"` mở **Quản lý Tài khoản**. | [ ] |

---

## Khối 6: Kiểm chứng Bền vững SQLite 14 Bảng & Reset Demo

| Mã | Màn hình / Quy trình | Thao tác kiểm thử chi tiết | Kết quả mong đợi | Đạt |
|---|---|---|---|---|
| **E2E-21** | Đóng hẳn App (Cold Restart) — Kiểm chứng 14 bảng SQLite | 1. Thực hiện tổng hợp: sửa Profile, cập nhật `RATE_12M`, eKYC gửi lại `Lần #2`, 1 giao dịch/đơn tiện ích `PAID`, 1 câu chat Chatbot.<br>2. Vuốt tắt hẳn ứng dụng (**Force Stop** trong Android App Info).<br>3. Mở lại app và đăng nhập. | Toàn bộ số dư mới, Profile mới, lãi suất mới, **số lần gửi eKYC `#2`**, đơn tiện ích `PAID`, lịch sử GD, Audit Log và lịch sử Chat **còn nguyên 100%**, không bị reset. | [ ] |
| **E2E-22** | Reset Demo từ User mặc định & User tạo mới | 1. Khi đang đăng nhập `customer` (hoặc `officer`) → bấm **Khôi phục dữ liệu mẫu (Reset Demo)**.<br>2. (Tùy chọn) Đăng nhập `khachmoi` (user do Officer tạo) → bấm **Reset Demo**. | 1. Làm sạch & nạp lại đủ **14 bảng** SQLite về trạng thái ban đầu (`Checking 50M`, `Saving 120M`, `RATE_12M 6.5%`, `eKYC PENDING`).<br>2. Nếu đang ở tài khoản tạo mới (`khachmoi`), app thông báo và tự đẩy về màn hình `LoginActivity`. | [ ] |
