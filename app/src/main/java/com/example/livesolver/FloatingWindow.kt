package com.example.livesolver

import android.content.ClipData
import android.content.ClipboardManager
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
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.abs

/** Cửa sổ nổi: kéo thả, thu nhỏ/mở rộng, ẩn thành bong bóng, chỉnh độ trong suốt, sao chép, tạm dừng, dừng. */
class FloatingWindow(
    private val ctx: Context,
    private val onTogglePause: () -> Unit,
    private val onStop: () -> Unit,
    private val onSendToChatGPT: (String) -> Unit,
) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val ui = Handler(Looper.getMainLooper())
    private val density = ctx.resources.displayMetrics.density
    private fun px(v: Int) = (v * density).toInt()

    private val lp = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START; x = px(16); y = px(120) }

    private var attached = false

    private val answers = TextView(ctx).apply {
        setTextColor(Color.WHITE); textSize = 14f; typeface = Typeface.MONOSPACE
        text = WAITING
    }
    private val status = TextView(ctx).apply { setTextColor(0xFFAAB7C4.toInt()); textSize = 11f }

    private fun chip(label: String, onClick: () -> Unit) = TextView(ctx).apply {
        text = label; setTextColor(Color.WHITE); textSize = 13f
        setPadding(px(10), px(6), px(10), px(6))
        background = GradientDrawable().apply { setColor(0x33FFFFFF); cornerRadius = px(10).toFloat() }
        setOnClickListener { onClick() }
    }

    private val pauseChip = chip("Tạm dừng") { onTogglePause() }
    private val title = TextView(ctx).apply {
        text = "⋮⋮ Đáp án"; setTextColor(Color.WHITE); textSize = 14f
        setPadding(px(6), px(6), px(6), px(6))
    }
    private lateinit var collapseChip: TextView
    private var expanded = true

    private val body = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private val panel = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(10), px(8), px(10), px(10))
        background = GradientDrawable().apply { setColor(0xEE101820.toInt()); cornerRadius = px(16).toFloat() }
        layoutParams = LinearLayout.LayoutParams(px(260), LinearLayout.LayoutParams.WRAP_CONTENT)
    }
    private val bubble = TextView(ctx).apply {
        text = "AI"; gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = 14f
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xEE1E88E5.toInt()) }
        layoutParams = LinearLayout.LayoutParams(px(44), px(44))
        visibility = View.GONE
    }
    private val root = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

    init {
        collapseChip = chip("—") { setExpanded(!expanded) }
        val hideChip = chip("Ẩn") { setHidden(true) }

        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(collapseChip)
            addView(View(ctx), LinearLayout.LayoutParams(px(6), 1))
            addView(hideChip)
        }

        val scroll = ScrollView(ctx).apply {
            addView(answers)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(160))
        }

        val opacity = SeekBar(ctx).apply {
            max = 70; progress = 70
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { root.alpha = 0.3f + p / 100f }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }

        val actions = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(chip("Sao chép") { copy() })
            addView(View(ctx), LinearLayout.LayoutParams(px(6), 1))
            addView(chip("Gửi ChatGPT") { onSendToChatGPT(answers.text.toString()) })
            addView(View(ctx), LinearLayout.LayoutParams(px(6), 1))
            addView(pauseChip)
            addView(View(ctx), LinearLayout.LayoutParams(px(6), 1))
            addView(chip("Dừng") { onStop() })
        }

        body.addView(scroll)
        body.addView(status)
        body.addView(opacity)
        body.addView(actions)
        panel.addView(header)
        panel.addView(body)
        root.addView(panel)
        root.addView(bubble)

        draggable(title, null)
        draggable(bubble) { setHidden(false) }
    }

    private fun draggable(v: View, onClick: (() -> Unit)?) {
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - tx).toInt(); val dy = (e.rawY - ty).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    lp.x = sx + dx; lp.y = sy + dy
                    if (attached) wm.updateViewLayout(root, lp)
                }
                MotionEvent.ACTION_UP -> if (!moved) onClick?.invoke()
            }
            true
        }
    }

    private fun setExpanded(e: Boolean) {
        expanded = e
        body.visibility = if (e) View.VISIBLE else View.GONE
        collapseChip.text = if (e) "—" else "+"
    }

    private fun setHidden(h: Boolean) {
        panel.visibility = if (h) View.GONE else View.VISIBLE
        bubble.visibility = if (h) View.VISIBLE else View.GONE
    }

    private fun copy() {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("answers", answers.text))
    }

    fun show() { ui.post { if (!attached) { wm.addView(root, lp); attached = true } } }
    fun remove() { ui.post { if (attached) { wm.removeView(root); attached = false } } }
    fun setAnswers(t: String) { ui.post { answers.text = if (t.isBlank()) WAITING else t } }
    fun setStatus(t: String) { ui.post { status.text = t } }
    fun setPaused(p: Boolean) { ui.post { pauseChip.text = if (p) "Tiếp tục" else "Tạm dừng" } }

    private companion object { const val WAITING = "Đang chờ câu hỏi…" }
}
