# SMS AI Assistant

Ứng dụng Android dùng Groq AI để tự động trả lời SMS trên điện thoại cá nhân.

## Chức năng
- Tự nhận SMS đến từ số điện thoại đã được cho phép.
- Gửi câu hỏi đến Groq API và tự gửi câu trả lời SMS về người gửi.
- Giới hạn câu trả lời tối đa 170 ký tự.
- Lưu lịch sử xử lý trên thiết bị.
- Mã hóa Groq API Key bằng Android Keystore.
- Chống xử lý lặp câu hỏi trong thời gian cấu hình.
- Xử lý nền bằng WorkManager.

## Cài đặt
1. Cài APK trên điện thoại Android.
2. Mở ứng dụng và cấp quyền Nhận SMS, Đọc SMS, Gửi SMS.
3. Vào **Cài đặt**, dán Groq API Key rồi nhấn **Lưu API Key**.
4. Nhấn **Kiểm tra kết nối AI**.
5. Thêm số điện thoại của máy gửi (SIM 1) vào danh sách được phép.
6. Bật **Trợ lý trả lời AI**.
7. Trong cài đặt SIM của Android, chọn **SIM 2** làm SIM mặc định gửi SMS.
8. Trên Xiaomi/MIUI, bật Tự khởi chạy và đặt tiết kiệm pin thành Không hạn chế.

## Build APK
GitHub Actions tự build APK debug khi có commit lên nhánh `main`.

Mở tab **Actions** → chọn **Android APK Build** → mở lần chạy thành công → tải artifact `SMS-AI-Assistant-debug`.

Có thể build thủ công bằng Android Studio hoặc:
```bash
./gradlew :app:assembleDebug
```

## Lưu ý
- Groq có hạn mức miễn phí; không bảo đảm miễn phí vô hạn.
- SMS có thể phát sinh cước theo nhà mạng. Tiếng Việt có dấu thường dùng nhiều phân đoạn SMS; 170 ký tự có thể thành nhiều SMS tính cước.
- Ứng dụng dùng SIM mặc định gửi SMS của Android. Hãy chọn SIM 2 làm SIM mặc định.
- Đây là APK cài thủ công cá nhân. Quyền SMS chịu chính sách hạn chế của Google Play nếu muốn phát hành lên Play Store.
- Không đưa Groq API Key vào GitHub hoặc chia sẻ công khai.
