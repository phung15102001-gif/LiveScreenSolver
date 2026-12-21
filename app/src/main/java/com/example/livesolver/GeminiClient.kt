package com.example.livesolver

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Gemini Developer API client.
 * Sends OCR text only; the captured screen image is not uploaded.
 */
class GeminiClient(private val key: String, private val model: String) {
    private val http = OkHttpClient.Builder()
        .callTimeout(90, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    suspend fun solve(qs: List<Question>): Map<Int, String> = withContext(Dispatchers.IO) {
        val input = JSONArray()
        qs.forEach {
            input.put(
                JSONObject()
                    .put("number", it.number)
                    .put("text", it.text)
            )
        }

        val prompt = """
            Hãy xử lý danh sách câu hỏi được nhận dạng bằng OCR. Có thể có lỗi chính tả hoặc ký tự.
            Đọc kỹ từng câu và các lựa chọn, xác định đúng nội dung câu hỏi.
            Trả lời bằng JSON hợp lệ theo đúng cấu trúc:
            {"answers":[{"number":1,"answer":"A"}]}
            Trắc nghiệm: chỉ ghi chữ cái đáp án; nếu chọn nhiều đáp án, phân cách bằng dấu phẩy.
            Câu tự luận: ghi đáp án ngắn gọn, chính xác.
            Nếu dữ liệu không đủ để xác định, ghi "?".
            Không thêm markdown hoặc nội dung ngoài JSON.

            Danh sách câu hỏi:
            $input
        """.trimIndent()

        val body = JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(
                        JSONObject().put(
                            "text",
                            "Bạn là trợ lý học tập. Ưu tiên độ chính xác; không tự bịa dữ kiện."
                        )
                    )
                )
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.1)
                    .put("responseMimeType", "application/json")
            )

        val encodedKey = URLEncoder.encode(key, Charsets.UTF_8.name())
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$encodedKey"
        val req = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        http.newCall(req).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = try {
                    JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                } catch (_: Exception) { "" }
                throw RuntimeException(
                    when (response.code) {
                        400 -> "Yêu cầu Gemini không hợp lệ${if (detail.isNotBlank()) ": $detail" else ""}"
                        401, 403 -> "API key Gemini không hợp lệ hoặc chưa được cấp quyền"
                        404 -> "Không tìm thấy model $model"
                        429 -> "Đã chạm giới hạn lượt gọi miễn phí của Gemini. Hãy đợi rồi thử lại."
                        else -> "Gemini API lỗi HTTP ${response.code}${if (detail.isNotBlank()) ": $detail" else ""}"
                    }
                )
            }

            val root = JSONObject(raw)
            val candidates = root.optJSONArray("candidates")
                ?: throw RuntimeException("Gemini không trả về câu trả lời")
            if (candidates.length() == 0) throw RuntimeException("Gemini trả về kết quả trống")

            val parts = candidates.getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
            val text = buildString {
                for (i in 0 until parts.length()) {
                    append(parts.getJSONObject(i).optString("text"))
                }
            }.trim()

            val jsonStart = text.indexOf('{')
            val jsonEnd = text.lastIndexOf('}')
            if (jsonStart < 0 || jsonEnd < jsonStart) {
                throw RuntimeException("Gemini trả về dữ liệu không đúng định dạng")
            }
            val answers = JSONObject(text.substring(jsonStart, jsonEnd + 1))
                .getJSONArray("answers")
            (0 until answers.length()).associate { index ->
                val item = answers.getJSONObject(index)
                item.getInt("number") to item.optString("answer", "?").trim().ifEmpty { "?" }
            }
        }
    }
}
