package com.smartmacro.app.engine

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlinx.coroutines.delay

/** จับภาพเมื่อมีคำขอเท่านั้น (on-demand) เพื่อลดการใช้ CPU/RAM */
class ScreenCaptureService : Service() {
    companion object {
        @Volatile var instance: ScreenCaptureService? = null
        fun start(ctx: Context, code: Int, data: Intent) {
            ctx.startForegroundService(Intent(ctx, ScreenCaptureService::class.java).putExtra("code", code).putExtra("data", data))
        }
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, ScreenCaptureService::class.java)) }
        suspend fun capture(): Bitmap? = instance?.grab()
    }

    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    @Volatile private var last: Bitmap? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("capture", "Screen capture", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "capture").setContentTitle("Smart Macro: เปิดการจับภาพหน้าจอ")
            .setSmallIcon(android.R.drawable.ic_media_play).build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        val code = intent?.getIntExtra("code", 0) ?: 0
        @Suppress("DEPRECATION") val data = intent?.getParcelableExtra<Intent>("data")
        if (data == null) { stopSelf(); return START_NOT_STICKY }
        try {
            val mpm = getSystemService(MediaProjectionManager::class.java)
            val p = mpm.getMediaProjection(code, data)
            p.registerCallback(object : MediaProjection.Callback() { override fun onStop() { release() } }, Handler(Looper.getMainLooper()))
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION") (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(dm)
            val r = ImageReader.newInstance(dm.widthPixels, dm.heightPixels, PixelFormat.RGBA_8888, 2)
            display = p.createVirtualDisplay("smartmacro", dm.widthPixels, dm.heightPixels, dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, null)
            projection = p; reader = r; instance = this
            MacroRuntime.log("เปิดการจับภาพหน้าจอแล้ว (${dm.widthPixels}x${dm.heightPixels})")
        } catch (e: Exception) {
            MacroRuntime.log("เปิดการจับภาพไม่สำเร็จ: ${e.message}"); stopSelf()
        }
        return START_NOT_STICKY
    }

    suspend fun grab(): Bitmap? {
        repeat(10) {
            val img = reader?.acquireLatestImage()
            if (img != null) {
                try {
                    val pl = img.planes[0]; val w = img.width; val h = img.height
                    val pad = pl.rowStride - pl.pixelStride * w
                    val full = Bitmap.createBitmap(w + pad / pl.pixelStride, h, Bitmap.Config.ARGB_8888)
                    full.copyPixelsFromBuffer(pl.buffer)
                    last = if (pad == 0) full else Bitmap.createBitmap(full, 0, 0, w, h)
                } finally { img.close() }
                return last
            }
            if (last != null) return last // หน้าจอไม่เปลี่ยน -> ใช้เฟรมล่าสุด
            delay(100)
        }
        return last
    }

    private fun release() {
        display?.release(); display = null
        reader?.close(); reader = null
        projection?.stop(); projection = null
        last = null; instance = null
    }

    override fun onDestroy() { release(); super.onDestroy() }
}
