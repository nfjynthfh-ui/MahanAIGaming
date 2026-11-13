package com.mahan.aigaming

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

class FloatingWidgetService : Service(), TextToSpeech.OnInitListener {
    companion object { const val EXTRA_GAME = "game_mode" }
    private lateinit var windowManager: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var widget: View? = null
    private var status: TextView? = null
    private var listenButton: TextView? = null
    private var details: LinearLayout? = null
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var listeningRequested = false
    private var collapsed = false
    private var ttsReady = false
    private var game = "Minecraft"
    private lateinit var speechIntent: Intent

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        game = intent?.getStringExtra(EXTRA_GAME) ?: game
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        tts = TextToSpeech(this, this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "هم‌تیمی‌ات داره گوش می‌ده؛ هر وقت خواستی صحبت کن")
        }
        createWidget()
    }

    private fun createWidget() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xF0122034.toInt()); cornerRadius = dp(20).toFloat()
                setStroke(dp(1), 0xFF29B6F6.toInt())
            }
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val avatar = ImageView(this).apply {
            setImageResource(R.drawable.ic_mahan_mascot)
            contentDescription = "آواتار Mahan AI"
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
        }
        val title = TextView(this).apply {
            text = "MAHAN AI  •  $game"
            textSize = 11f; setTextColor(0xFF62DFFF.toInt())
            setPadding(dp(7), 0, dp(5), 0)
        }
        val collapseButton = TextView(this).apply {
            text = "—"; textSize = 20f; setTextColor(0xFFEAF7FF.toInt())
            gravity = Gravity.CENTER; setPadding(dp(8), 0, dp(4), 0)
            setOnClickListener { toggleCollapsed() }
        }
        header.addView(avatar); header.addView(title, LinearLayout.LayoutParams(0, -2, 1f)); header.addView(collapseButton)
        status = TextView(this).apply {
            text = "هم‌تیمی آماده‌ست! 🎮\nبرای شروع، دسترسی صحبت کردن رو روشن کن."
            textSize = 11f; setTextColor(0xFFEAF4FF.toInt()); gravity = Gravity.CENTER
            setPadding(dp(4), dp(9), dp(4), dp(9))
        }
        listenButton = TextView(this).apply {
            text = "🎙 دسترسی صحبت کردن: خاموش"
            textSize = 11f; setTextColor(0xFF07111F.toInt()); gravity = Gravity.CENTER
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF52D5FF.toInt()); cornerRadius = dp(18).toFloat()
            }
            setOnClickListener { if (listeningRequested) stopListening() else startListening() }
        }
        val close = TextView(this).apply {
            text = "خروج از بازی ×"; textSize = 10f; setTextColor(0xFFFFA7A7.toInt()); gravity = Gravity.CENTER
            setPadding(dp(6), dp(8), dp(6), dp(2))
            setOnClickListener { stopSelf() }
        }
        details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(status); addView(listenButton); addView(close)
        }
        panel.addView(header); panel.addView(details)
        val params = WindowManager.LayoutParams(
            dp(218), WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = dp(12); y = dp(150) }
        title.setOnTouchListener(DragTouchListener(params))
        widget = panel
        windowManager.addView(panel, params)
    }

    private fun toggleCollapsed() {
        collapsed = !collapsed
        details?.visibility = if (collapsed) View.GONE else View.VISIBLE
        val params = widget?.layoutParams as? WindowManager.LayoutParams ?: return
        params.width = if (collapsed) dp(178) else dp(218)
        widget?.let { windowManager.updateViewLayout(it, params) }
    }

    private fun startListening() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            setStatus("مجوز میکروفون خاموشه؛ از تنظیمات گوشی فعالش کن.")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            setStatus("موتور تشخیص صدا روی این دستگاه در دسترس نیست.")
            return
        }
        listeningRequested = true
        listenButton?.text = "⏹ دسترسی صحبت کردن: روشن"
        setStatus("🎧 کانال صوتی فعاله؛ دارم به حرف‌هات گوش می‌دم…")
        createRecognizerIfNeeded()
        startRecognitionSession()
    }

    private fun createRecognizerIfNeeded() {
        if (recognizer != null) return
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {
                    if (listeningRequested) setStatus("🟢 کانال صوتی فعاله؛ بگو قهرمان!")
                }
                override fun onBeginningOfSpeech() { if (listeningRequested) setStatus("🎙 صدات رسید؛ دارم گوش می‌دم…") }
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    if (listeningRequested) setStatus("⚡ دارم حرفت رو پردازش می‌کنم…")
                }
                override fun onError(error: Int) {
                    if (!listeningRequested) return
                    setStatus("🔄 ارتباط صوتی لحظه‌ای مکث کرد؛ دوباره وصل می‌شم…")
                    scheduleRecognitionRestart(1000)
                }
                override fun onResults(results: android.os.Bundle?) {
                    if (!listeningRequested) return
                    val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (words.isBlank()) {
                        setStatus("صدات واضح نبود؛ دوباره بگو.")
                        scheduleRecognitionRestart(500)
                    } else {
                        answerLocally(words)
                    }
                }
                override fun onPartialResults(partialResults: android.os.Bundle?) {
                    val liveText = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (listeningRequested && !liveText.isNullOrBlank()) setStatus("🎧 دارم می‌شنوم: $liveText")
                }
                override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
            })
        }
    }

    private fun startRecognitionSession() {
        if (!listeningRequested) return
        try {
            createRecognizerIfNeeded()
            recognizer?.startListening(speechIntent)
        } catch (_: Exception) {
            scheduleRecognitionRestart(1200)
        }
    }

    private fun scheduleRecognitionRestart(delayMs: Long) {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            if (listeningRequested) {
                try { recognizer?.cancel() } catch (_: Exception) { }
                startRecognitionSession()
            }
        }, delayMs)
    }

    private fun stopListening() {
        listeningRequested = false
        handler.removeCallbacksAndMessages(null)
        try { recognizer?.cancel() } catch (_: Exception) { }
        listenButton?.text = "🎙 دسترسی صحبت کردن: خاموش"
        setStatus("🔴 کانال صوتی خاموش شد؛ هر وقت خواستی دوباره روشنش کن.")
    }

    private fun answerLocally(input: String) {
        val normalized = input.lowercase(Locale("fa", "IR"))
        val reply = when {
            normalized.contains("سلام") -> "سلام قهرمان! لابی آماده‌ست؛ بریم برای برد؟"
            normalized.contains("ماین") || normalized.contains("minecraft") -> "برای ماینکرافت آماده‌ام! بگو توی بقا، بدوارز یا ساخت‌وساز چه کمکی می‌خوای."
            normalized.contains("کالاف") || normalized.contains("کال آف") || normalized.contains("call of duty") -> "بزن بریم کالاف! برای لوداوت، تنظیمات یا تاکتیک بازی کمکت می‌کنم."
            normalized.contains("خوبی") -> "من فول شارژم رفیق! آماده‌ی راند بعدی‌ام."
            normalized.contains("خداحافظ") -> "فعلاً قهرمان؛ GG و تا راند بعد!"
            else -> "پیامت رسید: $input\nاین نسخه هنوز به مغز هوش مصنوعی آنلاین وصل نیست؛ اتصال گفت‌وگوی زنده باید از سرور امن فعال بشه."
        }
        setStatus("🗣 تو: $input\n\n🤖 هم‌تیمی: $reply")
        speak(reply)
    }

    private fun setStatus(value: String) { status?.text = value }

    private fun speak(value: String) {
        if (ttsReady) tts?.speak(value, TextToSpeech.QUEUE_FLUSH, null, "mahan_reply")
        else if (listeningRequested) scheduleRecognitionRestart(900)
    }

    override fun onInit(statusCode: Int) {
        ttsReady = statusCode == TextToSpeech.SUCCESS
        if (ttsReady) {
            tts?.language = Locale("fa", "IR")
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    if (listeningRequested) handler.post { scheduleRecognitionRestart(350) }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (listeningRequested) handler.post { scheduleRecognitionRestart(500) }
                }
            })
        }
    }

    private fun startAsForeground() {
        val channelId = "mahan_ai_gaming_overlay"
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(channelId, "Mahan AI Gaming", NotificationManager.IMPORTANCE_LOW))
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId).setContentTitle("Mahan AI Gaming فعال است")
                .setContentText("هم‌تیمی گیمینگ؛ برای توقف از برنامه استفاده کن")
                .setSmallIcon(android.R.drawable.ic_dialog_info).build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).setContentTitle("Mahan AI Gaming فعال است")
                .setContentText("هم‌تیمی گیمینگ")
                .setSmallIcon(android.R.drawable.ic_dialog_info).build()
        }
        startForeground(7, notification)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        stopListening()
        recognizer?.destroy(); recognizer = null
        tts?.stop(); tts?.shutdown(); tts = null
        widget?.let { windowManager.removeView(it) }
        widget = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private inner class DragTouchListener(private val params: WindowManager.LayoutParams) : View.OnTouchListener {
        private var downX = 0f; private var downY = 0f; private var startX = 0; private var startY = 0
        override fun onTouch(view: View, event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = params.x; startY = params.y
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX - (event.rawX - downX).toInt()
                    params.y = startY + (event.rawY - downY).toInt()
                    widget?.let { windowManager.updateViewLayout(it, params) }
                    return true
                }
                MotionEvent.ACTION_UP -> return true
            }
            return false
        }
    }
}
