package com.mahan.aigaming

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

class FloatingWidgetService : Service(), TextToSpeech.OnInitListener {
    private lateinit var windowManager: WindowManager
    private var widget: View? = null
    private var status: TextView? = null
    private var listenButton: TextView? = null
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isListening = false

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        tts = TextToSpeech(this, this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createWidget()
    }

    private fun createWidget() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(14, 12, 14, 12)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xF018263B.toInt()); cornerRadius = 28f
                setStroke(2, 0xFF29B6F6.toInt())
            }
        }
        val header = TextView(this).apply {
            text = "✦ MAHAN AI"
            textSize = 14f; setTextColor(0xFF52D5FF.toInt()); gravity = Gravity.CENTER
            setPadding(4, 2, 4, 8)
        }
        status = TextView(this).apply {
            text = "سلام رفیق!\nمن آماده‌ام 🎮"
            textSize = 12f; setTextColor(0xFFFFFFFF.toInt()); gravity = Gravity.CENTER
            setPadding(4, 4, 4, 8)
        }
        listenButton = TextView(this).apply {
            text = "🎙 صحبت با من"
            textSize = 12f; setTextColor(0xFF07111F.toInt()); gravity = Gravity.CENTER
            setPadding(12, 9, 12, 9)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF52D5FF.toInt()); cornerRadius = 24f
            }
            setOnClickListener { if (isListening) stopListening() else startListening() }
        }
        val close = TextView(this).apply {
            text = "بستن پنجره ×"; textSize = 11f; setTextColor(0xFFFFA7A7.toInt()); gravity = Gravity.CENTER
            setPadding(8, 8, 8, 2)
            setOnClickListener { stopSelf() }
        }
        panel.addView(header); panel.addView(status); panel.addView(listenButton); panel.addView(close)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 22; y = 180 }
        header.setOnTouchListener(DragTouchListener(params))
        widget = panel
        windowManager.addView(panel, params)
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            setStatus("تشخیص گفتار روی این دستگاه در دسترس نیست")
            speak("تشخیص گفتار روی این دستگاه در دسترس نیست")
            return
        }
        try {
            if (recognizer == null) recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: android.os.Bundle?) = setStatus("دارم گوش می‌دم…")
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() { isListening = false; listenButton?.text = "🎙 صحبت با من" }
                    override fun onError(error: Int) {
                        isListening = false; listenButton?.text = "🎙 صحبت با من"
                        setStatus("صدا واضح نبود؛ دوباره امتحان کن")
                    }
                    override fun onResults(results: android.os.Bundle?) {
                        isListening = false; listenButton?.text = "🎙 صحبت با من"
                        val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                        if (words.isNotBlank()) answerLocally(words) else setStatus("چیزی نشنیدم؛ دوباره بگو")
                    }
                    override fun onPartialResults(partialResults: android.os.Bundle?) = Unit
                    override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
                })
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "با هم‌تیمی‌ات صحبت کن")
            }
            isListening = true
            listenButton?.text = "⏹ توقف گوش‌دادن"
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            isListening = false
            setStatus("فعلاً نتونستم میکروفون رو باز کنم")
        }
    }

    private fun stopListening() {
        try { recognizer?.stopListening() } catch (_: Exception) { }
        isListening = false
        listenButton?.text = "🎙 صحبت با من"
        setStatus("گوش‌دادن متوقف شد")
    }

    private fun answerLocally(input: String) {
        val normalized = input.lowercase(Locale("fa", "IR"))
        val reply = when {
            normalized.contains("سلام") -> "سلام قهرمان! آماده‌ای بریم بازی؟"
            normalized.contains("ماین") || normalized.contains("minecraft") -> "برای ماینکرافت پایه‌ام! بگو توی بازی چه کمکی می‌خوای."
            normalized.contains("کالاف") || normalized.contains("کال آف") || normalized.contains("call of duty") -> "بزن بریم کالاف! می‌تونم فعلاً با راهنمایی صوتی کمکت کنم."
            normalized.contains("خوبی") -> "من خوبم رفیق، وقتی تو بازی می‌کنی بهترم!"
            normalized.contains("خداحافظ") -> "فعلاً قهرمان، هر وقت خواستی برگرد."
            else -> "حرفت رو شنیدم: $input. برای جواب هوشمند و آگاهی از اتفاقات بازی باید اتصال امن هوش مصنوعی به برنامه اضافه بشه."
        }
        setStatus("تو: $input\n\nهم‌تیمی: $reply")
        speak(reply)
    }

    private fun setStatus(value: String) { status?.text = value }
    private fun speak(value: String) {
        if (ttsReady) tts?.speak(value, TextToSpeech.QUEUE_FLUSH, null, "mahan_reply")
    }
    private var ttsReady = false
    override fun onInit(statusCode: Int) {
        ttsReady = statusCode == TextToSpeech.SUCCESS
        if (ttsReady) tts?.language = Locale("fa", "IR")
    }

    private fun startAsForeground() {
        val channelId = "mahan_ai_gaming_overlay"
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(channelId, "Mahan AI Gaming", NotificationManager.IMPORTANCE_LOW))
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId).setContentTitle("Mahan AI Gaming فعال است")
                .setContentText("هم‌تیمی شناور؛ برای توقف از برنامه استفاده کن")
                .setSmallIcon(android.R.drawable.ic_dialog_info).build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).setContentTitle("Mahan AI Gaming فعال است")
                .setContentText("هم‌تیمی شناور")
                .setSmallIcon(android.R.drawable.ic_dialog_info).build()
        }
        startForeground(7, notification)
    }

    override fun onDestroy() {
        if (isListening) stopListening()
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
                MotionEvent.ACTION_DOWN -> { downX = event.rawX; downY = event.rawY; startX = params.x; startY = params.y; return true }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX - (event.rawX - downX).toInt()
                    params.y = startY + (event.rawY - downY).toInt()
                    widget?.let { windowManager.updateViewLayout(it, params) }; return true
                }
            }
            return false
        }
    }
}