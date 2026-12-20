package com.example.livesolver

import android.graphics.Bitmap
import android.os.SystemClock
import kotlin.math.abs

/** Lọc khung hình rẻ tiền (64x64) trước khi chạy OCR: bỏ khung đang cuộn, khung không đổi, khung đen. */
class FrameGate {
    enum class Verdict { BLANK, SKIP, PROCESS }

    private var prev: IntArray? = null
    private var processed: IntArray? = null
    private var current: IntArray? = null
    private var processedAt = 0L

    fun check(bmp: Bitmap): Verdict {
        val n = 64
        val s = Bitmap.createScaledBitmap(bmp, n, n, true)
        val px = IntArray(n * n)
        s.getPixels(px, 0, n, 0, 0, n, n)
        if (s !== bmp) s.recycle()
        val luma = IntArray(px.size) {
            val c = px[it]
            (((c shr 16) and 0xFF) * 3 + ((c shr 8) and 0xFF) * 6 + (c and 0xFF)) / 10
        }
        current = luma

        // Vùng FLAG_SECURE / nội dung được Android bảo vệ sẽ ra khung đen hoàn toàn.
        if (luma.max() <= 3) { prev = luma; return Verdict.BLANK }

        val moving = prev?.let { diff(it, luma) > 0.5 } ?: true
        prev = luma
        if (moving) return Verdict.SKIP // đang cuộn/chuyển cảnh, đợi ổn định

        val p = processed
        val now = SystemClock.elapsedRealtime()
        return if (p == null || diff(p, luma) > 0.8 || now - processedAt > 4000) Verdict.PROCESS else Verdict.SKIP
    }

    fun markProcessed() {
        processed = current
        processedAt = SystemClock.elapsedRealtime()
    }

    fun reset() { processed = null }

    private fun diff(a: IntArray, b: IntArray): Double {
        var s = 0L
        for (i in a.indices) s += abs(a[i] - b[i])
        return s.toDouble() / a.size
    }
}
