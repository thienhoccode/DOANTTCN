# Dữ liệu mẫu — SRS-TTTN-N13: Ứng dụng điều chỉnh hành vi dùng thiết bị di động bằng gamification và học máy tại biên

> Toàn bộ dữ liệu là giả lập, sinh bằng chương trình với hạt giống cố định. Không có người, tổ chức hay hệ thống thật.

## Mục đích

Cung cấp tập sử dụng giả lập 14 ngày (6 ứng dụng hư cấu, 4 khung giờ) để cài sẵn làm dữ liệu huấn luyện/demo khi chưa có dữ liệu thật trên máy, quy tắc điểm, bộ câu gợi ý và đáp án điểm từng ngày.

## Danh mục tệp

| Tệp | Nội dung | Phục vụ |
|---|---|---|
| `su_dung_14_ngay.csv` | 331 dòng: ngày × ứng dụng × khung giờ × phút | FR-02, FR-05, NFR-03 |
| `su_dung_2_ngay_chua_du.csv` | Chỉ 2 ngày — để thử trạng thái 'chưa đủ dữ liệu' | FR-06 |
| `quy_tac.yaml` | Mục tiêu 220 phút, công thức điểm, ngưỡng đủ dữ liệu = 3 ngày | FR-04, FR-06 |
| `dap_an_diem_ngay.csv` | Tổng phút và điểm kỳ vọng mỗi ngày | FR-04 |
| `cau_goi_y.csv` | 5 câu gợi ý với điều kiện kích hoạt | FR-06 |

## Cách sử dụng

1. Đóng gói su_dung_14_ngay.csv vào assets/ của ứng dụng; nút 'Nạp dữ liệu mẫu' (chỉ bản debug) ghi vào Room.
2. Kiểm thử đơn vị computePoints với dap_an_diem_ngay.csv (14 ca).
3. Huấn luyện mô hình ngoài máy trên đặc trưng tổng hợp (phút theo khung giờ, theo nhóm ứng dụng); kiểm tra gợi ý hiện trong ứng dụng.
4. Nạp su_dung_2_ngay_chua_du.csv → màn hình gợi ý báo 'Chưa đủ dữ liệu'.
5. Bấm xóa dữ liệu → màn hình trống (FR-08).

## Kết quả mong đợi (đáp án để kiểm thử)

| Kiểm tra | Kết quả mong đợi |
|---|---|
| Số ngày vượt mục tiêu (điểm 0) | 6 |
| Điểm ngày đầu tiên | 11 (tổng 205 phút) |
| Tập 2 ngày | Hiển thị 'Chưa đủ dữ liệu' |
| Manifest | Không có android.permission.INTERNET |

## Lưu ý

- Tên gói com.lab.* là hư cấu.
- Dữ liệu giả lập chỉ để demo; thử nghiệm với người thật cần đồng ý và chỉ trên máy của thành viên nhóm.

## Sinh lại dữ liệu

`python gen_data.py <thư mục đầu ra>` trong thư mục `_build` — cùng hạt giống cho cùng kết quả.
