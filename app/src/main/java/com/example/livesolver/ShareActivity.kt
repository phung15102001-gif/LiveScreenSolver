package com.example.livesolver

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/** Nhận đoạn chữ được chia sẻ hoặc bôi đen từ ChatGPT rồi đưa về cửa sổ nổi. */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val t = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
            ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
        if (!t.isNullOrBlank()) startService(
            Intent(this, ScreenCaptureService::class.java)
                .setAction(ScreenCaptureService.ACTION_ANSWER)
                .putExtra("answer", t.toString())
        )
        finish()
    }
}
