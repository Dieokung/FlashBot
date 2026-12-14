package com.autotext.assistant.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.drawable.Icon
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.WindowManager
import com.autotext.assistant.engine.Engine
import kotlinx.coroutines.*

class CaptureService : Service() {
    companion object {
        const val ACTION_STOP = "com.autotext.assistant.STOP"
        private const val CHANNEL = "scan"
        fun emergencyStop(ctx: Context) {
            Engine.requestStopFlag()
            ctx.startService(Intent(ctx, CaptureService::class.java).setAction(ACTION_STOP))
        }
    }

    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var vd: VirtualDisplay? = null
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var w = 0
    private var h = 0
    private var dpi = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Engine.init(this)
        if (intent?.action == ACTION_STOP) { Engine.log("Emergency Stop"); stopAll(); return START_NOT_STICKY }
        startForeground(1, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        val code = intent?.getIntExtra("code", 0) ?: 0
        @Suppress("DEPRECATION")
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra("data", Intent::class.java) else intent?.getParcelableExtra("data")
        if (data == null) { Engine.log("ไม่ได้รับสิทธิ์จับภาพหน้าจอ"); stopAll(); return START_NOT_STICKY }
        try {
            val mpm = getSystemService(MediaProjectionManager::class.java)
            projection = mpm.getMediaProjection(code, data)
            projection!!.registerCallback(object : MediaProjection.Callback() { override fun onStop() { stopAll() } }, Handler(Looper.getMainLooper()))
            setupDisplay()
            job = scope.launch { Engine.run { grab() }; stopAll() }
        } catch (e: Exception) {
            Engine.log("เริ่มจับภาพหน้าจอไม่สำเร็จ: ${e.message}"); stopAll()
        }
        return START_NOT_STICKY
    }

    private fun displaySize(): Pair<Int, Int> {
        val d = getSystemService(DisplayManager::class.java).getDisplay(android.view.Display.DEFAULT_DISPLAY)
        val p = android.graphics.Point()
        @Suppress("DEPRECATION") d.getRealSize(p)
        return p.x to p.y
    }

    private fun setupDisplay() {
        val (dw, dh) = displaySize()
        w = dw; h = dh
        dpi = resources.displayMetrics.densityDpi
        reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        vd = projection!!.createVirtualDisplay("auto-text", w, h, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, null)
    }

    /** เกมส่วนใหญ่เป็นแนวนอน — ถ้าจอหมุนต้องปรับขนาดการจับภาพ ไม่งั้นภาพเพี้ยนและพิกัดแตะผิด */
    private fun rebuildIfRotated() {
        val (nw, nh) = displaySize()
        if (nw == w && nh == h) return
        w = nw; h = nh
        val old = reader
        reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        vd?.resize(w, h, dpi)
        vd?.setSurface(reader!!.surface)
        try { old?.close() } catch (_: Exception) {}
        Engine.log("จอหมุน: ปรับการจับภาพเป็น ${w}x${h}")
    }

    private fun grab(): Bitmap? {
        val before = w to h
        rebuildIfRotated()
        val rotated = before != (w to h)
        var img = reader?.acquireLatestImage()
        if (img == null && rotated) {
            // รอเฟรมแรกหลังหมุนจอ เพื่อไม่ให้ใช้ภาพเก่าผิดทิศทาง
            repeat(12) { if (img == null) { Thread.sleep(50); img = reader?.acquireLatestImage() } }
        }
        val im = img ?: return null
        try {
            val p = im.planes[0]
            val pad = p.rowStride - p.pixelStride * w
            val full = Bitmap.createBitmap(w + pad / p.pixelStride, h, Bitmap.Config.ARGB_8888)
            full.copyPixelsFromBuffer(p.buffer)
            return if (pad == 0) full else Bitmap.createBitmap(full, 0, 0, w, h)
        } finally { im.close() }
    }

    private fun stopAll() {
        Engine.running.value = false
        job?.cancel()
        try { vd?.release() } catch (_: Exception) {}
        try { reader?.close() } catch (_: Exception) {}
        try { projection?.stop() } catch (_: Exception) {}
        vd = null; reader = null; projection = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Scanner", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getService(this, 0, Intent(this, CaptureService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val act = Notification.Action.Builder(Icon.createWithResource(this, android.R.drawable.ic_delete), "Emergency Stop", pi).build()
        return Notification.Builder(this, CHANNEL)
            .setContentTitle("Auto Text Assistant Pro")
            .setContentText("กำลังสแกนหน้าจอ — กด Emergency Stop เพื่อหยุดทันที")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .addAction(act).setOngoing(true).build()
    }
}
