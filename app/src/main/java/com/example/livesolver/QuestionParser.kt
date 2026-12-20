package com.example.livesolver

private val OPTION = Regex("^\\(?([A-Da-d])[.)]\\s+(.*)")

data class Question(val number: Int, val text: String) {
    /** Token có gắn nhãn đáp án (A:, B:...) để đảo thứ tự phương án thì bị coi là câu khác. */
    val tokens: Set<String> by lazy {
        val out = HashSet<String>()
        for (line in text.lines()) {
            val m = OPTION.find(line.trim())
            val prefix = if (m != null) m.groupValues[1].lowercase() + ":" else ""
            val body = if (m != null) m.groupValues[2] else line
            body.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
                .forEach { out.add(prefix + it) }
        }
        out
    }
}

object QuestionParser {
    // Bỏ các dòng do chính cửa sổ nổi hiển thị ("Câu 1: A") để không tự đọc lại đáp án của mình.
    private val overlayLine = Regex("^câu\\s*\\d+\\s*[:：]\\s*[a-d?]$", RegexOption.IGNORE_CASE)
    private val marker = Regex("^(câu|cau|question|bài|bai|q)?\\s*(\\d{1,3})\\s*[.:)\\]]", RegexOption.IGNORE_CASE)

    fun parse(raw: String): List<Question> {
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() && !overlayLine.matches(it) }
        val result = mutableListOf<Question>()
        var cur = -1
        var last = 0
        val buf = StringBuilder()

        fun flush() {
            if (cur >= 0 && buf.length >= 6) result += Question(cur, buf.toString().trim())
            buf.clear()
        }

        for (line in lines) {
            val m = marker.find(line)
            if (m != null) {
                val hasPrefix = m.groupValues[1].isNotEmpty()
                val n = m.groupValues[2].toInt()
                if (hasPrefix || last == 0 || n == last + 1) {
                    flush()
                    cur = n
                    last = n
                    buf.append(line.substring(m.range.last + 1)).append('\n')
                    continue
                }
            }
            if (cur >= 0) buf.append(line).append('\n')
        }
        flush()

        if (result.isEmpty() && lines.count { OPTION.containsMatchIn(it) } >= 2) {
            result += Question(1, lines.joinToString("\n"))
        }
        return result
    }
}
