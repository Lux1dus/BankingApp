# Checklist Kiểm thử – Thành viên 1 (Core Banking & User Management)

## Tài khoản Demo
| Vai trò | Username | Mật khẩu | Trạng thái |
|---|---|---|---|
| Khách hàng (Chính) | `customer` | `123456` | `ACTIVE` (Có sẵn Checking, Saving, Mortgage) |
| Khách hàng 2 | `tranthibinh` | `123456` | `ACTIVE` |
| Khách hàng 3 | `lehoangcuong` | `123456` | `LOCKED` (Kiểm thử chặn đăng nhập) |
| Nhân viên (Officer) | `officer` | `123456` | `ACTIVE` |

---

## Kịch bản Kiểm thử trên Android Studio

| Mã | Trường hợp | Thao tác kiểm thử | Kết quả mong đợi | Trạng thái |
|---|---|---|---|---|
| **TC-M1-01** | Đăng nhập Customer | Nhập `customer` / `123456` → Đăng nhập | Vào `CustomerDashboardActivity`, hiện tên *Nguyễn Văn An*, số dư Checking, Saving (kèm lãi suất & lời tháng), Mortgage | [ ] |
| **TC-M1-02** | Đăng nhập Officer | Nhập `officer` / `123456` → Đăng nhập | Vào `OfficerDashboardActivity`, hiện tên *Lê Thu Hà*, thống kê số khách hàng & eKYC chờ duyệt | [ ] |
| **TC-M1-03** | Sai mật khẩu / TK bị khóa | Nhập sai mật khẩu hoặc `lehoangcuong` / `123456` | Thông báo *"Sai tên đăng nhập hoặc mật khẩu"*, không vào Dashboard | [ ] |
| **TC-M1-04** | Xem & Sửa Profile Customer | Ở Customer Dashboard → chọn **2. Hồ sơ Cá nhân** → sửa Họ tên / Email / SĐT → **Lưu thay đổi** | Lưu thành công, quay lại Dashboard thấy tên mới cập nhật; ghi Audit Log `CUSTOMER_PROFILE_UPDATED` | [ ] |
| **TC-M1-05** | Chi tiết Checking / Saving / Mortgage | Chọn **1. Quản lý Tài khoản** → bấm các tab lọc `Tất cả`, `Checking`, `Saving`, `Mortgage` | Tab lọc tô đậm đúng mục; Saving hiện lãi suất `6.5%/năm` & lời `650,000 VNĐ/tháng`; Mortgage hiện dư nợ, kỳ hạn 120 tháng, tiền trả theo **Tháng** & **2 Tuần** | [ ] |
| **TC-M1-06** | Đổi kỳ hạn trả Mortgage | Ở thẻ Mortgage → bấm **Đổi sang lịch trả Mỗi 2 Tuần** | Tiền thanh toán hiện hành đổi từ mức Tháng sang mức 2 Tuần (~1/2 tháng) và ghi Audit Log | [ ] |
| **TC-M1-07** | Officer Tạo khách hàng mới | Đăng nhập `officer` → chọn **1. Quản lý Khách hàng** → bấm **+ Tạo Khách hàng mới** → nhập thông tin (vd `khachmoi` / `123456`) | Tạo thành công khách hàng mới kèm tài khoản Checking ban đầu; thử đăng xuất và đăng nhập bằng `khachmoi` / `123456` vào được Dashboard | [ ] |
| **TC-M1-08** | Officer Sửa thông tin & Mở thêm TK | Trong **Quản lý Khách hàng** → bấm **Sửa thông tin** (đổi SĐT hoặc khóa/mở `LOCKED`) và bấm **+ Mở tài khoản** (chọn `SAVING` hoặc `MORTGAGE`) | Thông tin & danh sách tài khoản cập nhật ngay trên thẻ khách hàng | [ ] |
| **TC-M1-09** | Officer Cập nhật Lãi suất Saving | Ở Officer Dashboard → chọn **2. Cập nhật Lãi suất Tiết kiệm** → sửa kỳ hạn 12 tháng từ `6.5` thành `7.5` → Lưu | Hiển thị `7.5%/năm`; khi đăng nhập lại `customer` vào Saving thấy lợi nhuận tháng tăng từ `650,000` lên `750,000 VNĐ/tháng` | [ ] |
| **TC-M1-10** | Đồng bộ M1 ↔ M2 | Đăng nhập `customer`, nạp thêm `12,000,000 VNĐ` vào tài khoản Saving (`1002000654321`) qua M2 | Số dư Saving tăng lên `132,000,000 VNĐ` và lợi nhuận tháng trong mục Quản lý Tài khoản tự động tăng tương ứng | [ ] |
