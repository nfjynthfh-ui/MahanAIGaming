package com.mahan.aigaming

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class FloatingWidgetService : Service() {
    companion object {
        const val EXTRA_GAME = "game_mode"
        const val EXTRA_BACKEND_URL = "backend_url"
        const val EXTRA_APP_TOKEN = "app_access_token"
    }

    private lateinit var windowManager: WindowManager
    private var widget: View? = null
    private var status: TextView? = null
    private var listenButton: TextView? = null
    private var details: LinearLayout? = null
    private var listeningRequested = false
    private var collapsed = false
    private var game = "Minecraft"
    private var backendUrl = ""
    private var appToken = ""
    private var realtimeClient: RealtimeVoiceClient? = null
    private var headerTitle: TextView? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        game = intent?.getStringExtra(EXTRA_GAME) ?: game
        backendUrl = intent?.getStringExtra(EXTRA_BACKEND_URL) ?: backendUrl
        appToken = intent?.getStringExtra(EXTRA_APP_TOKEN) ?: appToken
        headerTitle?.text = "MAHAN AI  •  $game"
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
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
        headerTitle = title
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
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            setStatus("مجوز میکروفون خاموشه؛ از تنظیمات گوشی فعالش کن.")
            return
        }
        if (backendUrl.isBlank() || appToken.length < 32) {
            setStatus("اول نشانی HTTPS سرور و رمز جفت‌سازی رو در صفحه اصلی ذخیره کن.")
            return
        }
        listeningRequested = true
        listenButton?.text = "⏹ دسترسی صحبت کردن: روشن"
        setStatus("🔐 دارم کانال امن داش امیر رو آماده می‌کنم…")
        realtimeClient?.stop()
        realtimeClient = RealtimeVoiceClient(this, object : RealtimeVoiceClient.Listener {
            override fun onStatus(message: String) {
                if (listeningRequested) {
                    setStatus(message)
                    if (message.startsWith("اتصال برقرار نشد") || message.contains("ناموفق بود") || message.contains("پاسخ مناسبی نداد")) {
                        listeningRequested = false
                        realtimeClient = null
                        listenButton?.text = "🎙 دسترسی صحبت کردن: خاموش"
                    }
                }
            }
            override fun onTranscript(isAssistant: Boolean, text: String) {
                if (!listeningRequested) return
                setStatus(if (isAssistant) "😎 داش امیر: $text" else "🎙 تو: $text")
            }
        })
        realtimeClient?.start(backendUrl, appToken)
    }

    private fun stopListening() {
        listeningRequested = false
        realtimeClient?.stop()
        realtimeClient = null
        listenButton?.text = "🎙 دسترسی صحبت کردن: خاموش"
        setStatus("🔴 گفت‌وگوی زنده خاموش شد؛ هر وقت خواستی دوباره روشنش کن.")
    }

    private fun setStatus(value: String) { status?.text = value }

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
        widget?.let { windowManager.removeView(it) }
        widget = null
        headerTitle = null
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
