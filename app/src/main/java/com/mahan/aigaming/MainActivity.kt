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
import android.view.Gravity
import android.view.View
import android.widget.Button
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
        content.addView(makeButton("🎧 گفت‌وگوی زنده و هم‌زمان") {\n            status.text = "وضعیت: اتصال گفت‌وگوی زنده در انتظار راه‌اندازی سرور امن است"\n            toast("این حالت یعنی شنیدن و پاسخ‌دادن هم‌زمان در لحظه؛ برای فعال‌شدن واقعی باید سرور امن هوش مصنوعی وصل شود.")\n        })\n        content.addView(makeButton("🎙 مجوز میکروفون و گفت‌وگوی پیوسته") {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "مجوز میکروفون فعاله؛ از پنجره شناور روشنش کن", Toast.LENGTH_LONG).show()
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
                "• با «دسترسی صحبت کردن» میکروفون را روشن کن؛ تا وقتی خودت خاموشش نکنی، برنامه تلاش می‌کند شنیدن را ادامه دهد.\n" +
                "• گفت‌وگوی صوتی هوشمندِ واقعاً زنده و هم‌زمان (شنیدن و پاسخ‌دادن در لحظه) به سرور امن نیاز دارد؛ این نسخه هنوز به آن سرور وصل نیست و پاسخ‌های فعلی آزمایشی‌اند.\n" +
                "• مشاهده‌ی صفحه فقط بعد از تأیید پنجره‌ی رسمی اندروید فعال می‌شود. هر زمان خواستی می‌توانی آن را قطع کنی.\n" +
                "• هیچ کلید API یا رمز محرمانه‌ای را داخل برنامه یا چت وارد نکن.",
            12f, 0xFFA9BCD0.toInt()
        )
        info.setPadding(dp(14), dp(14), dp(14), dp(14))
        info.background = cardBackground(0xFF101B2B.toInt(), 0xFF263D59.toInt())
        content.addView(info)
        content.addView(text("MAHAN AI GAMING  •  BUILD 0.3.0", 10f, 0xFF66839F.toInt()).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(4))
        })

        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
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
        val intent = Intent(this, FloatingWidgetService::class.java).putExtra(FloatingWidgetService.EXTRA_GAME, selectedGame)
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
