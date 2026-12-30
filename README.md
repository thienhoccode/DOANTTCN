# Ứng dụng điều chỉnh hành vi dùng thiết bị di động bằng gamification và học máy tại biên
SRS-TTTN-N13, Nhóm 13: Nguyễn Nhật Thiện (DH52301848), Nguyễn Văn Hoàng Cung (DH52300211).

## Môi trường
Android (Kotlin, Jetpack Compose); minSdk 26, targetSdk 33, compileSdk 37; AGP 9.2.1; Gradle 9.4.1; Kotlin 2.2.10; JDK 17 trở lên.

## Dựng lại
    git clone https://github.com/thienhoccode/DOANTTCN.git
    cd DOANTTCN
    ./gradlew testDebugUnitTest
    ./gradlew assembleDebug
    ./gradlew installDebug
Mở ứng dụng, cấp quyền "Truy cập dữ liệu sử dụng". Tạo dữ liệu mẫu: Giới thiệu > Nạp dữ liệu mẫu (chỉ bản debug).

## Quy tắc điểm (FR-04)
- Tổng phút <= mục tiêu: điểm = 10 + (mục tiêu - tổng) // 10. Ví dụ mục tiêu 220, dùng 205: 11 điểm.
- Vượt mục tiêu: 0 điểm. Ví dụ dùng 222: 0 điểm.
- Ngày cũ giữ mục tiêu đã áp dụng ngày đó; mục tiêu mới có hiệu lực từ lần mở sau.

## Gợi ý (FR-05, FR-06)
Cần từ 3 ngày dữ liệu. Cây quyết định huấn luyện bằng `python ml/train.py` (scikit-learn) trên dữ liệu giả lập, sinh ra `GeneratedTree.kt`. Ứng dụng không khai báo quyền INTERNET.

## Dữ liệu
Dữ liệu mẫu trong `du_lieu_mau/` là giả lập. Xóa dữ liệu trong ứng dụng cũng đặt mốc để không đọc lại dữ liệu cũ từ hệ điều hành.
