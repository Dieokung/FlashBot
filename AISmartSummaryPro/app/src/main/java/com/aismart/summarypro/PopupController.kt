package com.aismart.summarypro

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.annotation.MainThread
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.aismart.summarypro.data.*
import com.aismart.summarypro.ui.AppTheme
import com.aismart.summarypro.ui.PopupContent
import kotlinx.coroutines.*
import kotlin.math.hypot

private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val reg = LifecycleRegistry(this)
    private val ssc = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = reg
    override val savedStateRegistry: SavedStateRegistry get() = ssc.savedStateRegistry

    init {
        ssc.performAttach()
        ssc.performRestore(null)
        reg.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() { reg.currentState = Lifecycle.State.DESTROYED }
}

/** FrameLayout ที่ลากได้จากส่วนหัว (ใช้พิกัด raw เพื่อไม่ให้สั่นเวลาหน้าต่างขยับ) */
private class DragFrame(
    ctx: Context,
    private val headerPx: Int,
    private val onMove: (Int, Int) -> Unit,
    private val onEnd: () -> Unit
) : FrameLayout(ctx) {
    private var lx = 0f
    private var ly = 0f
    private var sx = 0f
    private var sy = 0f
    private var inHeader = false
    private var dragging = false
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop

    private fun track(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sx = e.rawX; sy = e.rawY; lx = sx; ly = sy
                inHeader = e.y < headerPx
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> if (inHeader) {
                if (!dragging && hypot(e.rawX - sx, e.rawY - sy) > slop) {
                    dragging = true; lx = e.rawX; ly = e.rawY
                } else if (dragging) {
                    onMove((e.rawX - lx).toInt(), (e.rawY - ly).toInt())
                    lx = e.rawX; ly = e.rawY
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                dragging = false; onEnd()
            }
        }
        return dragging
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean = track(e)
    override fun onTouchEvent(e: MotionEvent): Boolean { track(e); return inHeader }
}

object PopupController {
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val items = mutableStateOf<List<SummaryEntity>>(emptyList())

    private var root: DragFrame? = null
    private var owner: OverlayOwner? = null
    private var vis: MutableTransitionState<Boolean>? = null
    private var wm: WindowManager? = null

    fun openIntent(ctx: Context, route: String = "history"): Intent =
        Intent(ctx, MainActivity::class.java)
            .putExtra("route", route)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    suspend fun showIfNeeded(ctx: Context, force: Boolean = false) {
        val app = ctx.applicationContext
        val s = Prefs(app).current()
        if (!force && (!s.monitoring || !s.popupEnabled)) return
        var list = AppDb.get(app).dao().popupItems()
        if (s.onlyImportant) list = list.filter { it.importance >= 1 || it.pinned }
        if (list.isEmpty() && !force) return
        if (Settings.canDrawOverlays(app)) {
            withContext(Dispatchers.Main) { show(app, list, s) }
        } else if (list.isNotEmpty()) {
            // ทางเลือกทดแทนเมื่อไม่ได้รับสิทธิ์แสดงทับแอปอื่น: แจ้งเตือนสรุป
            postNotification(app, list, s.showOnLock)
        }
    }

    suspend fun notifyOnLock(ctx: Context) {
        val app = ctx.applicationContext
        val s = Prefs(app).current()
        if (!s.popupEnabled) return
        var list = AppDb.get(app).dao().popupItems()
        if (s.onlyImportant) list = list.filter { it.importance >= 1 || it.pinned }
        if (list.isNotEmpty()) postNotification(app, list, true)
    }

    fun postNotification(app: Context, list: List<SummaryEntity>, publicOnLock: Boolean) {
        if (Build.VERSION.SDK_INT >= 33 &&
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val pi = PendingIntent.getActivity(
            app, 0, openIntent(app), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val count = list.sumOf { it.messageCount }
        val pub = NotificationCompat.Builder(app, App.CHANNEL_SUMMARY)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("AI Smart Summary")
            .setContentText("มีสรุปใหม่ ${list.size} รายการ")
            .build()
        val n = NotificationCompat.Builder(app, App.CHANNEL_SUMMARY)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("สรุป $count ข้อความ")
            .setContentText(list.first().text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(list.joinToString("\n") { "• ${it.appLabel}: ${it.text}" }))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setVisibility(if (publicOnLock) NotificationCompat.VISIBILITY_PUBLIC else NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(if (publicOnLock) null else pub)
            .build()
        NotificationManagerCompat.from(app).notify(1001, n)
    }

    @MainThread
    private fun show(app: Context, list: List<SummaryEntity>, s: AppSettings) {
        items.value = list
        if (root != null) {
            vis?.targetState = true
            return
        }
        try {
            val density = app.resources.displayMetrics.density
            val manager = app.getSystemService(WindowManager::class.java)
            wm = manager
            val o = OverlayOwner()
            owner = o
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                x = s.popupX; y = s.popupY
                title = "AISummaryPopup"
            }
            val tv = MutableTransitionState(false).apply { targetState = true }
            vis = tv

            lateinit var frame: DragFrame
            frame = DragFrame(
                app, (64 * density).toInt(),
                onMove = { dx, dy ->
                    params.x += dx; params.y += dy
                    runCatching { manager.updateViewLayout(frame, params) }
                },
                onEnd = {
                    val x = params.x; val y = params.y
                    scope.launch { Prefs(app).edit { it[K.popupX] = x; it[K.popupY] = y } }
                }
            )
            val widthDp = when (s.popupSize) { 0 -> 280; 2 -> 360; else -> 320 }
            val cv = ComposeView(app).apply {
                setContent {
                    AppTheme {
                        PopupContent(
                            items = items.value,
                            widthDp = widthDp,
                            vis = tv,
                            onClose = { closeAndMarkSeen() },
                            onOpen = {
                                app.startActivity(openIntent(app))
                                closeAndMarkSeen()
                            },
                            onPin = { id -> pin(id) },
                            onRemoved = { remove() }
                        )
                    }
                }
            }
            frame.addView(cv)
            frame.setViewTreeLifecycleOwner(o)
            frame.setViewTreeSavedStateRegistryOwner(o)
            root = frame
            manager.addView(frame, params)
        } catch (e: Exception) {
            remove()
        }
    }

    private fun closeAndMarkSeen() {
        val ids = items.value.map { it.id }
        val app = root?.context?.applicationContext
        if (app != null && ids.isNotEmpty()) {
            scope.launch { AppDb.get(app).dao().markSeen(ids) }
        }
        vis?.targetState = false
    }

    private fun pin(id: Long) {
        val app = root?.context?.applicationContext ?: return
        scope.launch {
            AppDb.get(app).dao().togglePin(id)
            val fresh = items.value.map { if (it.id == id) it.copy(pinned = !it.pinned) else it }
            withContext(Dispatchers.Main) { items.value = fresh }
        }
    }

    @MainThread
    private fun remove() {
        root?.let { r -> runCatching { wm?.removeView(r) } }
        owner?.destroy()
        root = null; owner = null; vis = null
    }

    /** หยุดทันที: ปิด Popup โดยไม่รอแอนิเมชัน */
    fun dismissNow() {
        main.post { remove() }
    }
}
