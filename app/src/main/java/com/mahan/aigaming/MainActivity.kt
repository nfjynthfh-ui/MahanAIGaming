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
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val screenCaptureRequest = 4102
    private val permissionRequest = 4103
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        requestBasicPermissions()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 30, 28, 30)
            setBackgroundColor(0xFF080D18.toInt())
        }
        val title = TextView(this).apply {
            text = "MAHAN AI GAMING"
            textSize = 25f
            setTextColor(0xFF42C8FF.toInt())
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "هم‌تیمی شناور تو برای Minecraft و Call of Duty\nنسخه آزمایشی ۰.۲"
            textSize = 15f
            setTextColor(0xFFEAF4FF.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 14, 0, 22)
        }
        status = TextView(this).apply {
            text = "وضعیت: آماده راه‌اندازی"
            textSize = 13f
            setTextColor(0xFF9FB2C8.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 16)
        }
        val overlayPermission = makeButton("۱) اجازه نمایش روی بازی‌ها") {
            if (Settings.canDrawOverlays(this)) toast("اجازه پنجره شناور فعال است")
            else startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        val start = makeButton("۲) نمایش هم‌تیمی شناور") { startCompanion() }
        val stop = makeButton("بستن هم‌تیمی شناور") {
            stopService(Intent(this, FloatingWidgetService::class.java))
            status.text = "وضعیت: پنجره شناور بسته شد"
        }
        val share = makeButton("۳) اجازه مشاهده صفحه بازی") { requestScreenCapture() }
        val stopShare = makeButton("توقف مشاهده صفحه") {
            stopService(Intent(this, ScreenCaptureService::class.java))
            status.text = "وضعیت: اشتراک صفحه متوقف شد"
        }
        val note = TextView(this).apply {
            text = "میکروفون و صدای پاسخ در پنجره شناور کار می‌کند. مشاهده صفحه فقط بعد از تأیید پنجره رسمی اندروید آغاز می‌شود. برای پاسخ هوشمند واقعی و تحلیل تصویر، هنوز باید سرور امن هوش مصنوعی متصل شود؛ در این نسخه چیزی از صفحه یا صدای تو به اینترنت فرستاده نمی‌شود."
            textSize = 12f
            setTextColor(0xFF9FB2C8.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 0)
        }
        listOf(title, subtitle, status, overlayPermission, start, stop, share, stopShare, note).forEach(root::addView)
        setContentView(root)
    }

    private fun makeButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { action() }
    }

    private fun requestBasicPermissions() {
        val needed = mutableListOf<String>()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) needed += Manifest.permission.RECORD_AUDIO
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) needed += Manifest.permission.POST_NOTIFICATIONS
        if (needed.isNotEmpty()) requestPermissions(needed.toTypedArray(), permissionRequest)
    }

    private fun startCompanion() {
        if (!Settings.canDrawOverlays(this)) {
            toast("اول اجازه نمایش روی برنامه‌های دیگر را فعال کن")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), permissionRequest)
            return
        }
        val intent = Intent(this, FloatingWidgetService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
        status.text = "وضعیت: هم‌تیمی شناور فعال است"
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
                status.text = "وضعیت: اجازه مشاهده صفحه فعال شد؛ برای توقف از دکمه توقف استفاده کن"
            } else toast("اجازه مشاهده صفحه داده نشد")
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}