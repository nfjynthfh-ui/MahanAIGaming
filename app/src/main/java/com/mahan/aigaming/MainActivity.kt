package com.mahan.aigaming

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val screenCaptureRequest = 4102
    private val permissionRequest = 4103
    private lateinit var status: TextView
    private lateinit var gameStatus: TextView
    private lateinit var backendUrlInput: EditText
    private lateinit var appTokenInput: EditText
    private var selectedGame = "Minecraft"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        requestBasicPermissions()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
            setBackgroundColor(0xFF080D18.toInt())
        }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(16), dp(14), dp(16))
            background = cardBackground(0xFF111F33.toInt(), 0xFF17618A.toInt())
        }
        val avatar = ImageView(this).apply {
            setImageResource(R.drawable.ic_mahan_mascot)
            contentDescription = "آواتار هم‌تیمی هوشمند"
            layoutParams = LinearLayout.LayoutParams(dp(76), dp(76))
        }
        val heroText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        heroText.addView(text("MAHAN AI GAMING", 20f, 0xFF55D8FF.toInt(), true))
        heroText.addView(text("هم‌تیمی هوشمند کنار دستت توی بازی 🎮", 13f, 0xFFEAF4FF.toInt()))
        hero.addView(avatar)
        hero.addView(heroText, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(hero)

        content.addView(sectionTitle("⚔️ انتخاب میدان نبرد"))
        val gameRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val minecraft = makeButton("⛏ ماینکرافت") { selectGame("Minecraft") }
        val cod = makeButton("🎯 کالاف دیوتی") { selectGame("Call of Duty") }
        gameRow.addView(minecraft, LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginEnd = dp(6) })
        gameRow.addView(cod, LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginStart = dp(6) })
        content.addView(gameRow)
        gameStatus = text("مود انتخاب‌شده: Minecraft", 12f, 0xFF8BDFFF.toInt())
        gameStatus.gravity = Gravity.CENTER
        gameStatus.setPadding(0, dp(8), 0, 0)
        content.addView(gameStatus)

        content.addView(sectionTitle("🔐 اتصال امن به داش امیر"))
        content.addView(text("نشانی HTTPS سرور اختصاصی", 12f, 0xFFB7D5EA.toInt()))
        backendUrlInput = editField("مثلاً https://your-server.example", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        backendUrlInput.setText(getPreferences(MODE_PRIVATE).getString("backend_url", ""))
        content.addView(backendUrlInput)
        content.addView(text("رمز جفت‌سازی برنامه (نه کلید OpenAI)", 12f, 0xFFB7D5EA.toInt()).apply {
            setPadding(0, dp(10), 0, dp(2))
        })
        appTokenInput = editField("رمز خصوصی‌ای که روی سرور ساخته شده", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        appTokenInput.setText(getPreferences(MODE_PRIVATE).getString("app_access_token", ""))
        content.addView(appTokenInput)
        content.addView(makeButton("💾 ذخیره تنظیمات اتصال") { saveConnectionSettings() })
        content.addView(text("کلید اصلی OpenAI را اینجا وارد نکن. برای ساخت و نگهداری سرور از یک بزرگ‌تر کمک بگیر.", 11f, 0xFFFFD18B.toInt()).apply {
            setPadding(dp(4), dp(6), dp(4), 0)
        })

        content.addView(sectionTitle("🎙️ ارتباط با هم‌تیمی"))
        status = text("وضعیت: آماده‌ی ورود به بازی", 13f, 0xFFD8E8F7.toInt())
        status.gravity = Gravity.CENTER
        status.setPadding(dp(10), dp(12), dp(10), dp(12))
        status.background = cardBackground(0xFF101B2B.toInt(), 0xFF263D59.toInt())
        content.addView(status)

        content.addView(makeButton("🚀 فعال‌کردن پنجره‌ی شناور روی بازی") { startCompanion() })
        content.addView(makeButton("🛑 بستن هم‌تیمی شناور") {
            stopService(Intent(this, FloatingWidgetService::class.java))
            status.text = "وضعیت: هم‌تیمی از بازی خارج شد"
        })
        content.addView(makeButton("🎧 راهنمای گفت‌وگوی زنده") {
            toast("بعد از تنظیم نشانی HTTPS و رمز جفت‌سازی سرور، پنجره شناور را باز کن و دسترسی صحبت کردن را روشن کن.")
        })
        content.addView(makeButton("🎙 مجوز میکروفون") {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                toast("مجوز میکروفون فعاله؛ از پنجره شناور روشنش کن.")
            } else requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), permissionRequest)
        })

        content.addView(sectionTitle("🖥️ دیدن صفحه‌ی بازی"))
        content.addView(makeButton("👁 اجازه‌ی مشاهده‌ی صفحه‌ی بازی") { requestScreenCapture() })
        content.addView(makeButton("⏹ قطع مشاهده‌ی صفحه") {
            stopService(Intent(this, ScreenCaptureService::class.java))
            status.text = "وضعیت: دسترسی مشاهده‌ی صفحه قطع شد"
        })

        val info = text(
            "🎮 راهنمای مأموریت\n" +
                "• پنجره‌ی کوچک را روی بازی جابه‌جا کن و هر وقت خواستی بازش کن.\n" +
                "• با «دسترسی صحبت کردن» کانال صوتی واقعی را روشن کن؛ برای خاموش‌کردنش همان دکمه را بزن.\n" +
                "• برای اتصال باید سرور امن با HTTPS و رمز جفت‌سازی تنظیم شده باشد؛ هزینه API جدا از اشتراک ChatGPT است.\n" +
                "• مشاهده‌ی صفحه فقط بعد از تأیید پنجره‌ی رسمی اندروید فعال می‌شود و فعلاً تصویر بازی به مدل ارسال نمی‌شود.\n" +
                "• رمز جفت‌سازی را خصوصی نگه دار و کلید API را هیچ‌وقت داخل APK یا چت وارد نکن.",
            12f, 0xFFA9BCD0.toInt()
        )
        info.setPadding(dp(14), dp(14), dp(14), dp(14))
        info.background = cardBackground(0xFF101B2B.toInt(), 0xFF263D59.toInt())
        content.addView(info)
        content.addView(text("MAHAN AI GAMING  •  BUILD 0.4.0", 10f, 0xFF66839F.toInt()).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(4))
        })

        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
    }

    private fun editField(hintText: String, type: Int) = EditText(this).apply {
        hint = hintText
        inputType = type
        singleLine = true
        textSize = 13f
        setTextColor(0xFFEAF7FF.toInt())
        setHintTextColor(0xFF8197AC.toInt())
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = cardBackground(0xFF101B2B.toInt(), 0xFF31516E.toInt())
        layoutParams = LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(5) }
    }

    private fun saveConnectionSettings(): Boolean {
        val url = backendUrlInput.text.toString().trim().trimEnd('/')
        val token = appTokenInput.text.toString().trim()
        if (url.isNotBlank()) {
            val uri = Uri.parse(url)
            if (uri.scheme != "https" && uri.host != "10.0.2.2" && uri.host != "127.0.0.1" && uri.host != "localhost") {
                toast("برای امنیت، نشانی سرور باید HTTPS باشد.")
                return false
            }
        }
        getPreferences(MODE_PRIVATE).edit()
            .putString("backend_url", url)
            .putString("app_access_token", token)
            .apply()
        toast("تنظیمات اتصال روی همین گوشی ذخیره شد.")
        return true
    }

    private fun selectGame(game: String) {
        selectedGame = game
        gameStatus.text = "مود انتخاب‌شده: $game"
        status.text = "وضعیت: هم‌تیمی برای $game آماده‌ست 🎮"
    }

    private fun sectionTitle(value: String) = text(value, 16f, 0xFF55D8FF.toInt(), true).apply {
        setPadding(dp(2), dp(22), dp(2), dp(10))
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun makeButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 13f
        setTextColor(0xFFEAF7FF.toInt())
        background = cardBackground(0xFF15314B.toInt(), 0xFF2588B8.toInt())
        setPadding(dp(10), dp(10), dp(10), dp(10))
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(9) }
    }

    private fun cardBackground(fill: Int, stroke: Int) = android.graphics.drawable.GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(18).toFloat()
        setStroke(dp(1), stroke)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun requestBasicPermissions() {
        val needed = mutableListOf<String>()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) needed += Manifest.permission.RECORD_AUDIO
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) needed += Manifest.permission.POST_NOTIFICATIONS
        if (needed.isNotEmpty()) requestPermissions(needed.toTypedArray(), permissionRequest)
    }

    private fun startCompanion() {
        if (!Settings.canDrawOverlays(this)) {
            toast("برای ورود هم‌تیمی به داخل بازی، اجازه نمایش روی برنامه‌های دیگر رو فعال کن")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), permissionRequest)
            return
        }
        if (!saveConnectionSettings()) return
        val prefs = getPreferences(MODE_PRIVATE)
        val intent = Intent(this, FloatingWidgetService::class.java)
            .putExtra(FloatingWidgetService.EXTRA_GAME, selectedGame)
            .putExtra(FloatingWidgetService.EXTRA_BACKEND_URL, prefs.getString("backend_url", ""))
            .putExtra(FloatingWidgetService.EXTRA_APP_TOKEN, prefs.getString("app_access_token", ""))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
        status.text = "وضعیت: هم‌تیمی شناور وارد بازی شد!"
    }

    private fun requestScreenCapture() {
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), screenCaptureRequest)
    }

    @Deprecated("Android activity result API kept simple for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == screenCaptureRequest) {
            if (resultCode == RESULT_OK && data != null) {
                val service = Intent(this, ScreenCaptureService::class.java).apply {
                    putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service) else startService(service)
                status.text = "وضعیت: اجازه‌ی مشاهده‌ی صفحه فعاله؛ هر وقت خواستی قطعش کن"
            } else toast("مجوز مشاهده‌ی صفحه داده نشد؛ بدون اجازه وارد صفحه نمی‌شیم")
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
