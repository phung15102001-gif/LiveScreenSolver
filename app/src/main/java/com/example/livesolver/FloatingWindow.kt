package com.example.livesolver

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/** Cửa sổ nổi nhỏ gọn: chỉ hiển thị nội dung đáp án, kéo bằng chạm giữ, có nút đóng. */
class FloatingWindow(
    private val ctx: Context,
    private val onTogglePause: () -> Unit,
    private val onStop: () -> Unit,
    private val onTap: () -> Unit,
) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val ui = Handler(Looper.getMainLooper())
    private val density = ctx.resources.displayMetrics.density
    private fun px(v: Int) = (v * density).toInt()

    private val lp = WindowManager.LayoutParams(
        px(180), WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START; x = px(16); y = px(120) }

    private var attached = false

    private val answer = TextView(ctx).apply {
        text = "Đang chờ đáp án…"
        setTextColor(Color.WHITE)
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 15
        setPadding(px(10), px(8), px(4), px(8))
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    }

    private val close = TextView(ctx).apply {
        text = "×"
        textSize = 19f
        setTextColor(0xFFE8EDF2.toInt())
        gravity = Gravity.CENTER
        setPadding(px(7), px(2), px(7), px(2))
        contentDescription = "Đóng cửa sổ nổi"
        setOnClickListener { onStop() }
    }

    private val root = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = GradientDrawable().apply {
            setColor(0xF0202630.toInt())
            cornerRadius = px(13).toFloat()
            setStroke(px(1), 0x55FFFFFF.toInt())
        }
        elevation = px(8).toFloat()
        addView(answer)
        addView(close, LinearLayout.LayoutParams(px(30), px(40)))
        minimumHeight = px(65)
    }

    init {
        // Chạm giữ để kéo; chạm ngắn gửi câu hỏi đã OCR sang ứng dụng ChatGPT.
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragging = false
        var longPress = false
        val longPressTask = Runnable { longPress = true }
        root.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = lp.x; startY = lp.y
                    dragging = false; longPress = false
                    ui.postDelayed(longPressTask, 350)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (longPress || abs(dx) > px(8) || abs(dy) > px(8)) {
                        ui.removeCallbacks(longPressTask)
                        dragging = true
                        lp.x = startX + dx; lp.y = startY + dy
                        if (attached) wm.updateViewLayout(root, lp)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    ui.removeCallbacks(longPressTask)
                    if (!dragging && event.actionMasked == MotionEvent.ACTION_UP) {
                        onTap()
                    }
                    true
                }
                else -> true
            }
        }
    }

    fun bounds(): android.graphics.Rect {
        if (!attached) return android.graphics.Rect()
        val p = IntArray(2)
        root.getLocationOnScreen(p)
        return android.graphics.Rect(p[0], p[1], p[0] + root.width, p[1] + root.height)
    }

    fun show() { ui.post { if (!attached) { wm.addView(root, lp); attached = true } } }
    fun remove() { ui.post { if (attached) { wm.removeView(root); attached = false } } }

    /** Nội dung hiển thị có thể dài hơn thì cửa sổ tự tăng chiều cao, chiều rộng giữ 180dp. */
    fun setAnswers(t: String) {
        ui.post {
            answer.text = if (t.isBlank()) "Đang chờ đáp án…" else t
            answer.requestLayout()
        }
    }
    fun setStatus(t: String) { /* Cửa sổ tối giản không hiển thị trạng thái phụ. */ }
    fun setPaused(p: Boolean) { /* Điều khiển tạm dừng vẫn nằm trong thông báo hệ thống. */ }
}
