package com.example.livesolver

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class SolverClient(private val url: String, private val token: String) {
    private val http = OkHttpClient.Builder().callTimeout(40, TimeUnit.SECONDS).build()

    /** Chỉ gửi văn bản các câu hỏi mới (không gửi ảnh, không gửi toàn bộ màn hình). */
    suspend fun solve(qs: List<Question>): Map<Int, String> = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        qs.forEach { arr.put(JSONObject().put("number", it.number).put("text", it.text)) }
        val body = JSONObject().put("questions", arr).toString()
            .toRequestBody("application/json".toMediaType())
        val req = Request.Builder().url(url).post(body).apply {
            if (token.isNotBlank()) header("Authorization", "Bearer $token")
        }.build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw RuntimeException("HTTP ${r.code}")
            val a = JSONObject(r.body!!.string()).getJSONArray("answers")
            val out = HashMap<Int, String>()
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out[o.getInt("number")] = o.getString("answer")
            }
            out
        }
    }
}
