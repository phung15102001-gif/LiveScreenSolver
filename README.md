# Live Screen OCR + ChatGPT Share

Ứng dụng nhận diện chữ trên màn hình bằng ML Kit OCR trên thiết bị. Người dùng chủ động nhấn “Gửi ChatGPT” trong cửa sổ nổi để chia sẻ câu hỏi sang ứng dụng ChatGPT.

## Build APK
Mở thư mục LiveScreenSolver trong Android Studio và chạy `gradle assembleDebug`.

## Giới hạn
ChatGPT Free không cung cấp API để ứng dụng bên thứ ba tự động gửi câu hỏi và lấy câu trả lời. Bản này dùng Android share sheet; người dùng cần chọn ChatGPT và gửi nội dung trong ChatGPT. Không có Backend, API key hoặc Render.
