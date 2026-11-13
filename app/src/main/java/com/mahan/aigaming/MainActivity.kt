package com.mahan.aigaming

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private val screenCaptureRequest = 4102
    private val permissionRequest = 4103
    private lateinit var status: TextView
    private lateinit var gameStatus: TextView
    private lateinit var backendUrlInput: EditText
    private lateinit var appTokenInput: EditText
    private var selectedGame = "Minecraft"
    private val http = OkHttpClient.Builder()
        .callTimeout(8, TimeUnit.SECONDS)
        .connectTimeout(5, TimeUnit.SECONDS)
        .build()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedGame = getPreferences(MODE_PRIVATE).getString("selected_game", "Minecraft") ?: "Minecraft"
        buildScreen()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(20))
            setBackgroundColor(0xFF070C16.toInt())
        }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(15), dp(17), dp(15), dp(17))
            background = cardBackground(0xFF10233A.toInt(), 0xFF1E91C3.toInt(), 22)
        }
        val avatar = ImageView(this).apply {
            setImageResource(R.drawable.ic_mahan_mascot)
            contentDescription = "آواتار داش امیر"
            layoutParams = LinearLayout.LayoutParams(dp(82), dp(82))
        }
        val heroText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        heroText.addView(text("MAHAN AI GAMING", 19f, 0xFF65DFFF.toInt(), true))
        heroText.addView(text("داش امیر، هم‌تیمی هوشمند تو 🎮", 13f, 0xFFEAF5FF.toInt()))
        heroText.addView(text("نسخه آزمایشی • 0.5.0", 10f, 0xFF91AFC8.toInt()))
        hero.addView(avatar)
        hero.addView(heroText, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(hero)

        status = text("● آماده‌ام، قهرمان! اول بازی رو انتخاب کن.", 12f, 0xFFBDEEFF.toInt(), true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(13), dp(12), dp(13))
            background = cardBackground(0xFF102034.toInt(), 0xFF24516D.toInt(), 16)
        }
        content.addView(status, matchWidth().apply { topMargin = dp(12) })

        content.addView(sectionTitle("01  /  انتخاب بازی"))
        val gameRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val minecraft = makeButton("⛏  MINECRAFT", true) { selectGame("Minecraft") }
        val cod = makeButton("🎯  CALL OF DUTY", true) { selectGame("Call of Duty") }
        gameRow.addView(minecraft, LinearLayout.LayoutParams(0, dp(58), 1f).apply { marginEnd = dp(6) })
        gameRow.addView(cod, LinearLayout.LayoutParams(0, dp(58), 1f).apply { marginStart = dp(6) })
        content.addView(gameRow)
        gameStatus = text("", 11f, 0xFF7CDFFF.toInt()).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(2))
        }
        content.addView(gameStatus)
        selectGame(selectedGame)

        content.addView(sectionTitle("02  /  ورود به بازی"))
        val playCard = card(0xFF101D30.toInt(), 0xFF24516D.toInt())
        playCard.addView(text("پنجره شناور رو روی بازی بیار و هر وقت خواستی با من حرف بزن.", 12f, 0xFFDCEBFA.toInt()))
        playCard.addView(makeButton("🚀  فعال‌کردن هم‌تیمی شناور", false) { startCompanion() })
        playCard.addView(makeButton("✕  بستن پنجره شناور", false) {
            stopService(Intent(this, FloatingWidgetService::class.java))
            setStatus("هم‌تیمی شناور بسته شد.")
        })
        content.addView(playCard)

        content.addView(sectionTitle("03  /  اتصال واقعی داش امیر"))
        val connectionCard = card(0xFF101D30.toInt(), 0xFF24516D.toInt())
        connectionCard.addView(text("برای گفت‌وگوی صوتی زنده، سرور امن لازم است. کلید اصلی OpenAI فقط روی سرور می‌ماند.", 12f, 0xFFDCEBFA.toInt()))
        connectionCard.addView(text("نشانی HTTPS سرور", 11f, 0xFF8FCBE8.toInt()).apply { setPadding(0, dp(12), 0, dp(3)) })
        backendUrlInput = editField("https://your-secure-server.example")
        backendUrlInput.setText(getPreferences(MODE_PRIVATE).getString("backend_url", ""))
        connectionCard.addView(backendUrlInput)
        connectionCard.addView(text("رمز جفت‌سازی خصوصی برنامه", 11f, 0xFF8FCBE8.toInt()).apply { setPadding(0, dp(10), 0, dp(3)) })
        appTokenInput = editField("رمز سرور؛ نه کلید OpenAI", true)
        appTokenInput.setText(getPreferences(MODE_PRIVATE).getString("app_access_token", ""))
        connectionCard.addView(appTokenInput)
        connectionCard.addView(makeButton("💾  ذخیره تنظیمات اتصال", false) { saveConnectionSettings() })
        connectionCard.addView(makeButton("🔎  آزمایش دسترسی به سرور", false) { testBackend() })
        connectionCard.addView(text("نکته: اشتراک ChatGPT شامل اعتبار API نیست. برای ساخت سرور و هزینه‌های احتمالی از والد یا سرپرست کمک بگیر. رمزها و کدهای ورودت رو برای هیچ‌کس نفرست.", 10f, 0xFFFFD18B.toInt()).apply {
            setPadding(0, dp(9), 0, 0)
        })
        content.addView(connectionCard)

        content.addView(sectionTitle("04  /  میکروفون و حریم خصوصی"))
        val privacyCard = card(0xFF101D30.toInt(), 0xFF24516D.toInt())
        privacyCard.addView(text("🎙  میکروفون فقط وقتی روشن می‌شود که خودت در پنجره شناور دکمه «دسترسی صحبت کردن» را بزنی.", 12f, 0xFFDCEBFA.toInt()))
        privacyCard.addView(makeButton("🎤  بررسی مجوز میکروفون", false) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                toast("مجوز میکروفون فعاله.")
            } else requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), permissionRequest)
        })
        privacyCard.addView(text("🖥  اشتراک صفحه با اجازه رسمی اندروید شروع می‌شود. پس از تأیید اندروید، وقتی گفت‌وگوی زنده وصل باشد، تصویر کم‌حجم صفحه برای تحلیل به هوش مصنوعی فرستاده می‌شود.", 12f, 0xFFDCEBFA.toInt()).apply {
            setPadding(0, dp(12), 0, dp(4))
        })
        privacyCard.addView(makeButton("👁  اجازه مشاهده صفحه بازی", false) { requestScreenCapture() })
        privacyCard.addView(makeButton("⏹  قطع اشتراک صفحه", false) {
            stopService(Intent(this, ScreenCaptureService::class.java))
            setStatus("اشتراک صفحه متوقف شد.")
        })
        content.addView(privacyCard)

        content.addView(sectionTitle("05  /  راهنمای سریع"))
        val guide = card(0xFF0D1929.toInt(), 0xFF1D3C55.toInt())
        guide.addView(text(
            "• بازی رو انتخاب کن.\n" +
            "• پنجره شناور رو فعال کن و اجازه نمایش روی برنامه‌های دیگر رو بده.\n" +
            "• برای صحبت زنده، سرور HTTPS و رمز جفت‌سازی معتبر لازم داری.\n" +
            "• برای انتقال تصویر، اجازه اندروید رو خودت تأیید کن و گفت‌وگوی زنده رو وصل کن؛ هر زمان خواستی اشتراک رو قطع کن.\n" +
            "• این نسخه آزمایشی است؛ اتصال صوتی و ارسال تصویر باید روی گوشی واقعی تست شوند.",
            11f, 0xFFAFC4D8.toInt()
        ))
        content.addView(guide)
        content.addView(text("MAHAN AI GAMING  •  MADE FOR MAHAN ♥", 10f, 0xFF59758F.toInt()).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(20), 0, dp(8))
        })

        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
    }

    private fun card(fill: Int, stroke: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(14), dp(14), dp(14))
        background = cardBackground(fill, stroke, 18)
        layoutParams = matchWidth().apply { topMargin = dp(3) }
    }

    private fun sectionTitle(value: String) = text(value, 14f, 0xFF62DFFF.toInt(), true).apply {
        setPadding(dp(2), dp(20), dp(2), dp(9))
        gravity = Gravity.START
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setLineSpacing(dp(3).toFloat(), 1f)
    }

    private fun editField(hintText: String, secret: Boolean = false) = EditText(this).apply {
        hint = hintText
        inputType = if (secret) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                    else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        setSingleLine(true)
        textSize = 12f
        setTextColor(0xFFEAF7FF.toInt())
        setHintTextColor(0xFF8197AC.toInt())
        setPadding(dp(12), dp(8), dp(12), dp(8))
        background = cardBackground(0xFF0A1422.toInt(), 0xFF31516E.toInt(), 12)
        layoutParams = matchWidth().apply { topMargin = dp(4) }
    }

    private fun makeButton(label: String, prominent: Boolean, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 12f
        setTextColor(0xFFEAF7FF.toInt())
        background = if (prominent) cardBackground(0xFF16496A.toInt(), 0xFF43CFFF.toInt(), 16)
                     else cardBackground(0xFF142A40.toInt(), 0xFF2C6687.toInt(), 14)
        setPadding(dp(10), dp(8), dp(10), dp(8))
        setOnClickListener { action() }
        layoutParams = matchWidth().apply { topMargin = dp(8) }
    }

    private fun cardBackground(fill: Int, stroke: Int, radius: Int) = android.graphics.drawable.GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), stroke)
    }

    private fun matchWidth() = LinearLayout.LayoutParams(-1, -2)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun selectGame(game: String) {
        selectedGame = game
        gameStatus.text = "بازی انتخاب‌شده: $game"
        getPreferences(MODE_PRIVATE).edit().putString("selected_game", game).apply()
    }

    private fun setStatus(message: String) {
        status.text = "● $message"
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
        if (token.isNotBlank() && token.length < 32) {
            toast("رمز جفت‌سازی باید حداقل ۳۲ نویسه باشد.")
            return false
        }
        getPreferences(MODE_PRIVATE).edit()
            .putString("backend_url", url)
            .putString("app_access_token", token)
            .apply()
        toast("تنظیمات اتصال روی همین گوشی ذخیره شد.")
        return true
    }

    private fun testBackend() {
        if (!saveConnectionSettings()) return
        val url = backendUrlInput.text.toString().trim().trimEnd('/')
        if (url.isBlank()) {
            toast("اول نشانی سرور رو وارد کن.")
            return
        }
        setStatus("در حال آزمایش دسترسی به سرور…")
        Thread {
            try {
                val request = Request.Builder().url("$url/health").get().build()
                http.newCall(request).execute().use { response ->
                    runOnUiThread {
                        if (response.isSuccessful) setStatus("سرور در دسترسه؛ مرحله بعد بررسی اتصال صوتی است.")
                        else setStatus("سرور پاسخ داد، اما وضعیت مناسب نیست: HTTP ${response.code}")
                    }
                }
            } catch (error: Exception) {
                runOnUiThread { setStatus("آزمایش سرور ناموفق بود: ${error.message ?: "خطای شبکه"}") }
            }
        }.start()
    }

    private fun startCompanion() {
        if (!Settings.canDrawOverlays(this)) {
            toast("برای نمایش هم‌تیمی روی بازی، اجازه نمایش روی برنامه‌های دیگر رو فعال کن.")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), permissionRequest)
            toast("برای فعال شدن سرویس صوتی، مجوز میکروفون رو تأیید کن.")
            return
        }
        if (!saveConnectionSettings()) return
        val prefs = getPreferences(MODE_PRIVATE)
        val intent = Intent(this, FloatingWidgetService::class.java)
            .putExtra(FloatingWidgetService.EXTRA_GAME, selectedGame)
            .putExtra(FloatingWidgetService.EXTRA_BACKEND_URL, prefs.getString("backend_url", ""))
            .putExtra(FloatingWidgetService.EXTRA_APP_TOKEN, prefs.getString("app_access_token", ""))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
        setStatus("هم‌تیمی شناور وارد بازی شد؛ هر وقت خواستی جمعش کن.")
    }

    private fun requestScreenCapture() {
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), screenCaptureRequest)
    }

    @Deprecated("Kept simple for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == screenCaptureRequest) {
            if (resultCode == RESULT_OK && data != null) {
                val service = Intent(this, ScreenCaptureService::class.java).apply {
                    putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service) else startService(service)
                setStatus("اشتراک صفحه با اجازه تو فعاله؛ با وصل‌شدن گفت‌وگوی زنده، فریم‌ها برای تحلیل ارسال می‌شن.")
            } else toast("مجوز مشاهده صفحه داده نشد؛ بدون اجازه ادامه نمی‌دیم.")
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
