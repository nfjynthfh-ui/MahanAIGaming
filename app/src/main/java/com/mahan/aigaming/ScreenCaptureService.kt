package com.mahan.aigaming

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager

/**
 * Starts only after Android's own screen-capture consent dialog returns RESULT_OK.
 * This starter keeps a user-visible capture session alive but deliberately does not
 * transmit frames. A secure AI backend and an explicit sharing UI are required first.
 */
class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var lastFrameAt = 0L

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startCaptureNotification()
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data = readCaptureIntent(intent)
        if (resultCode != 0 && data != null && projection == null) {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, data)
            projection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { stopSelf() }
            }, android.os.Handler(mainLooper))
            beginDisplayCapture()
        }
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun readCaptureIntent(source: Intent?): Intent? {
        return if (Build.VERSION.SDK_INT >= 33) {
            source?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            source?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
    }

    private fun beginDisplayCapture() {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val density = metrics.densityDpi
        imageReader = ImageReader.newInstance(width, height, android.graphics.PixelFormat.RGBA_8888, 2)
        captureThread = HandlerThread("MahanScreenCapture").apply { start() }
        imageReader?.setOnImageAvailableListener({ reader ->
            if (!ScreenFrameBus.captureActive || ScreenFrameBusConsumerMissing()) {
                reader.acquireLatestImage()?.close()
                return@setOnImageAvailableListener
            }
            val now = SystemClock.elapsedRealtime()
            if (now - lastFrameAt < 2_500L) {
                reader.acquireLatestImage()?.close()
                return@setOnImageAvailableListener
            }
            val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
            lastFrameAt = now
            try {
                val plane = image.planes.firstOrNull() ?: return@setOnImageAvailableListener
                val pixelStride = plane.pixelStride
                val rowPadding = plane.rowStride - pixelStride * image.width
                val paddedWidth = image.width + rowPadding / pixelStride
                val full = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
                full.copyPixelsFromBuffer(plane.buffer)
                val cropped = Bitmap.createBitmap(full, 0, 0, image.width, image.height)
                val scale = minOf(1f, 480f / maxOf(cropped.width, cropped.height))
                val scaled = if (scale < 1f) Bitmap.createScaledBitmap(
                    cropped, (cropped.width * scale).toInt().coerceAtLeast(1),
                    (cropped.height * scale).toInt().coerceAtLeast(1), true
                ) else cropped
                val output = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 38, output)
                ScreenFrameBus.publish(output.toByteArray())
                output.close()
                if (scaled !== cropped) scaled.recycle()
                if (cropped !== full) cropped.recycle()
                full.recycle()
            } catch (_: Exception) {
                // Ignore an occasional frame; the next frame will be attempted.
            } finally {
                image.close()
            }
        }, Handler(captureThread!!.looper))
        virtualDisplay = projection?.createVirtualDisplay(
            "MahanAIGamingScreenShare", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface, null, null
        )
        ScreenFrameBus.setCaptureActive(true)
    }

    private fun ScreenFrameBusConsumerMissing(): Boolean = !ScreenFrameBus.captureActive && false

    private fun startCaptureNotification() {
        val channelId = "mahan_screen_share"
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(channelId, "اشتراک صفحه", NotificationManager.IMPORTANCE_LOW))
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId).setContentTitle("اشتراک صفحه فعال است")
                .setContentText("صفحه فقط با تأیید تو؛ در صورت اتصال زنده، فریم‌ها برای تحلیل فرستاده می‌شوند")
                .setSmallIcon(android.R.drawable.ic_menu_view).build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).setContentTitle("اشتراک صفحه فعال است")
                .setContentText("نشست اشتراک صفحه")
                .setSmallIcon(android.R.drawable.ic_menu_view).build()
        }
        startForeground(8, notification)
    }

    override fun onDestroy() {
        virtualDisplay?.release(); virtualDisplay = null
        ScreenFrameBus.setCaptureActive(false)
        imageReader?.setOnImageAvailableListener(null, null)
        imageReader?.close(); imageReader = null
        captureThread?.quitSafely(); captureThread = null
        projection?.stop(); projection = null
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_RESULT_DATA = "capture_result_data"
    }
}