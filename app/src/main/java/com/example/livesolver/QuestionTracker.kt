package com.example.livesolver

/** Lưu trạng thái câu đã xử lý: tránh gửi trùng, phát hiện câu bị đổi, nhớ đáp án khi cuộn lại. */
class QuestionTracker {
    private class Entry(val tokens: Set<String>, var answer: String? = null)

    private val entries = ArrayList<Entry>()

    private fun similarity(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.count { it in b }
        return inter.toDouble() / (a.size + b.size - inter)
    }

    // Ngưỡng 0.9 để chịu được nhiễu nhỏ của OCR giữa các khung hình.
    private fun find(t: Set<String>): Entry? = entries.firstOrNull { similarity(it.tokens, t) >= 0.9 }

    /** Trả về các câu mới hoặc đã bị thay đổi, đồng thời đánh dấu "đang xử lý". */
    @Synchronized
    fun fresh(qs: List<Question>): List<Question> = qs.filter { q ->
        if (find(q.tokens) == null) {
            entries.add(Entry(q.tokens))
            if (entries.size > 300) entries.removeAt(0)
            true
        } else false
    }

    @Synchronized
    fun setAnswer(q: Question, answer: String) {
        find(q.tokens)?.answer = answer
    }

    @Synchronized
    fun fail(q: Question) {
        entries.removeAll { it.tokens == q.tokens }
    }

    @Synchronized
    fun view(qs: List<Question>): List<Pair<Int, String?>> = qs.map { it.number to find(it.tokens)?.answer }
}
