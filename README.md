# Live Screen Solver — Gemini API

Bản này đã chuyển phần gọi AI từ OpenAI sang **Gemini Developer API**.

## Tính năng
- Nhận diện chữ trên màn hình bằng ML Kit OCR.
- Chỉ gửi phần văn bản OCR tới Gemini; không tải ảnh chụp màn hình lên API.
- Model mặc định: `gemini-3.8-flash` (có thể đổi trong ứng dụng).
- Hiển thị đáp án trong cửa sổ nổi nhỏ, có thể kéo và đóng.
- Nếu chưa nhập API key, ứng dụng vẫn giữ luồng chia sẻ thủ công như bản gốc.

## Thiết lập API key
1. Tạo API key trong Google AI Studio.
2. Mở ứng dụng, dán key vào ô **Gemini API key**.
3. Giữ model mặc định `gemini-3.8-flash` (hoặc nhập model ID được tài khoản/API của bạn hỗ trợ).
4. Bấm **Bật nhận diện màn hình** và cấp quyền cần thiết cho Android.

API key được lưu cục bộ trong SharedPreferences của ứng dụng. Không chia sẻ APK có chứa key cá nhân; mỗi người nên tự nhập key của mình. Với ứng dụng phát hành công khai, nên chuyển API call qua backend có xác thực thay vì nhúng key trong APK.

## Chi phí và quyền riêng tư
Gemini API có hạn mức miễn phí theo model/dự án và các giới hạn tốc độ/lượt gọi. Miễn phí không có nghĩa là không giới hạn. Hạn mức thực tế cần kiểm tra trong Google AI Studio / trang giới hạn API của dự án.

Dữ liệu gửi bằng tầng miễn phí có thể được Google sử dụng để cải thiện sản phẩm theo điều khoản áp dụng. Không gửi mật khẩu, mã OTP, dữ liệu cá nhân hoặc nội dung nhạy cảm. Người dùng cần tự kiểm tra chính sách dữ liệu hiện hành trước khi sử dụng.

## Build
Mở thư mục `LiveScreenSolver` bằng Android Studio, đồng bộ Gradle rồi chạy:

```bash
gradle assembleDebug
```

APK debug thường nằm tại `app/build/outputs/apk/debug/app-debug.apk`.
