package com.example.livesolver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlin.math.max
import kotlin.math.min

class ScreenCaptureService : Service() {

    companion object {
        const val ACTION_START = "start"
        const val ACTION_TOGGLE = "toggle"
        const val ACTION_STOP = "stop"
        private const val CHANNEL = "live_solver"
        private const val NOTIF_ID = 1
    }

    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var overlay: FloatingWindow? = null
    private var thread: HandlerThread? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val tracker = QuestionTracker()
    private val gate = FrameGate()
    private val sensitive = Regex("(mật khẩu|password|cvv|số thẻ|card number|otp|mã xác thực)", RegexOption.IGNORE_CASE)

    @Volatile private var paused = false
    @Volatile private var busy = false
    @Volatile private var lastAt = 0L
    @Volatile private var visible: List<Question> = emptyList()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start(intent)
            ACTION_TOGGLE -> togglePause()
            ACTION_STOP -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun start(intent: Intent) {
        if (projection != null) return
        createChannel()
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else startForeground(NOTIF_ID, notif)

        val code = intent.getIntExtra("code", 0)
        val data = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra("data", Intent::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra<Intent>("data")
        if (data == null) { stopSelf(); return }


        val t = HandlerThread("capture").also { it.start() }
        thread = t
        val bg = Handler(t.looper)

        val mpm = getSystemService(MediaProjectionManager::class.java)
        projection = mpm.getMediaProjection(code, data).also { p ->
            // Android 14+ bắt buộc đăng ký callback trước khi tạo VirtualDisplay.
            p.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { stopSelf() }
            }, bg)
        }

        overlay = FloatingWindow(
            this,
            onTogglePause = { togglePause() },
            onStop = { stopSelf() },
            onSendToChatGPT = { questionText -> shareWithChatGPT(questionText) }
        ).also { it.show() }
        setupCapture(bg)
    }

    private fun setupCapture(bg: Handler) {
        val wm = getSystemService(WindowManager::class.java)
        val w: Int; val h: Int; val dpi: Int
        if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            w = b.width(); h = b.height(); dpi = resources.configuration.densityDpi
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
            w = dm.widthPixels; h = dm.heightPixels; dpi = dm.densityDpi
        }
        val scale = min(1f, 2000f / max(w, h))
        val cw = (w * scale).toInt(); val ch = (h * scale).toInt()

        val r = ImageReader.newInstance(cw, ch, PixelFormat.RGBA_8888, 2)
        reader = r
        display = projection!!.createVirtualDisplay(
            "live-solver", cw, ch, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, null
        )
        r.setOnImageAvailableListener({ onFrame(it) }, bg)
    }

    private fun onFrame(r: ImageReader) {
        val img = r.acquireLatestImage() ?: return
        val now = SystemClock.elapsedRealtime()
        if (paused || busy || now - lastAt < 500) { img.close(); return }
        lastAt = now
        val bmp = try { img.toBitmap() } finally { img.close() }

        when (gate.check(bmp)) {
            FrameGate.Verdict.PROCESS -> {
                busy = true
                scope.launch {
                    try { handleFrame(bmp) }
                    catch (e: Exception) { overlay?.setStatus("Lỗi: ${e.message}") }
                    finally { bmp.recycle(); busy = false }
                }
            }
            FrameGate.Verdict.BLANK -> {
                overlay?.setStatus("Màn hình trống hoặc được Android bảo vệ")
                bmp.recycle()
            }
            FrameGate.Verdict.SKIP -> bmp.recycle()
        }
    }

    private suspend fun handleFrame(bmp: Bitmap) {
        val text = recognizer.process(InputImage.fromBitmap(bmp, 0)).await().text
        gate.markProcessed()

        if (sensitive.containsMatchIn(text)) {
            overlay?.setStatus("Bỏ qua: màn hình có thể chứa thông tin nhạy cảm")
            return
        }
        val qs = QuestionParser.parse(text)
        if (qs.isEmpty()) {
            overlay?.setStatus("Chưa nhận diện được câu hỏi")
            overlay?.setAnswers("Chưa thấy câu hỏi. Hãy mở nội dung bài tập rõ nét trên màn hình.")
            return
        }
        val prompt = "Hãy trả lời các câu hỏi sau. Chỉ đưa đáp án cuối cùng, giữ nguyên số thứ tự câu hỏi, không giải thích.\n\n" +
            qs.joinToString("\n\n") { "Câu ${it.number}:\n${it.text}" }
        overlay?.setAnswers(prompt)
        overlay?.setStatus("Đã nhận diện ${qs.size} câu. Nhấn Gửi ChatGPT để mở ChatGPT.")
    }

    private fun shareWithChatGPT(text: String) {
        if (text.isBlank() || text.startsWith("Chưa thấy câu hỏi")) {
            overlay?.setStatus("Chưa có câu hỏi để gửi")
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(send, "Gửi câu hỏi đến ChatGPT").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(chooser)
    }

    private fun togglePause() {
        paused = !paused
        overlay?.setPaused(paused)
        overlay?.setStatus(if (paused) "Đã tạm dừng" else "")
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Live Solver", NotificationManager.IMPORTANCE_LOW))
    }

    private fun pi(action: String, code: Int) = PendingIntent.getService(
        this, code, Intent(this, ScreenCaptureService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(android.R.drawable.ic_menu_view)
        .setContentTitle("Live Solver đang nhận diện màn hình")
        .setContentText("Chạm “Dừng ngay” để tắt hoàn toàn")
        .setOngoing(true)
        .addAction(0, "Tạm dừng/Tiếp tục", pi(ACTION_TOGGLE, 1))
        .addAction(0, "Dừng ngay", pi(ACTION_STOP, 2))
        .build()

    override fun onDestroy() {
        scope.cancel()
        reader?.setOnImageAvailableListener(null, null)
        display?.release()
        reader?.close()
        projection?.stop()
        overlay?.remove()
        thread?.quitSafely()
        recognizer.close()
        super.onDestroy()
    }
}

private fun Image.toBitmap(): Bitmap {
    val p = planes[0]
    val pad = p.rowStride - p.pixelStride * width
    val raw = Bitmap.createBitmap(width + pad / p.pixelStride, height, Bitmap.Config.ARGB_8888)
    raw.copyPixelsFromBuffer(p.buffer)
    return if (pad == 0) raw else Bitmap.createBitmap(raw, 0, 0, width, height).also { raw.recycle() }
}
