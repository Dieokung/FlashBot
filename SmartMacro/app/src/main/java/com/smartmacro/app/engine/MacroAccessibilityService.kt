package com.smartmacro.app.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Bundle
import android.os.SystemClock
import android.util.Base64
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.smartmacro.app.data.ActionType
import com.smartmacro.app.data.AppDatabase
import com.smartmacro.app.data.MacroAction
import com.smartmacro.app.data.RunEntity
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private const val STOP_INDEX = -100

class MacroAccessibilityService : AccessibilityService() {
    companion object { @Volatile var instance: MacroAccessibilityService? = null }

    private data class PlayArgs(val name: String, val actions: List<MacroAction>, val loops: Int, val speed: Float)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var playJob: Job? = null
    private val paused = MutableStateFlow(false)
    private val wm by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }
    private var controlView: View? = null
    private var labelView: TextView? = null
    private var statusView: TextView? = null
    private var statusJob: Job? = null
    private var lastResult = "พร้อม"
    private var lastPlay: PlayArgs? = null
    private var recOverlay: View? = null
    private var recStopBtn: View? = null
    private var recParams: WindowManager.LayoutParams? = null
    private var recLastEnd = 0L
    private var cropViews: List<View> = emptyList()

    override fun onServiceConnected() { instance = this; MacroRuntime.log("Accessibility service connected") }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() { stopPlayback() }
    override fun onUnbind(intent: Intent?): Boolean {
        stopPlayback(); stopRecording(); closeCrop(); hideControls(); instance = null; scope.cancel()
        return super.onUnbind(intent)
    }

    private fun overlayParams(w: Int, h: Int, flags: Int, gravity: Int = Gravity.TOP or Gravity.START) =
        WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.TRANSLUCENT)
            .also { it.gravity = gravity }

    /** แอปที่ผู้ใช้ห้ามควบคุม (Settings > รายชื่อแอปที่ห้ามควบคุม) */
    private fun isBlocked(): Boolean {
        val set = Prefs.blocked(this); if (set.isEmpty()) return false
        val pkg = rootInActiveWindow?.packageName?.toString()
        return pkg != null && pkg in set
    }

    // ---------- External keyboard recording ----------
    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!MacroRuntime.recording.value) return false
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return false
        val dev = event.device ?: return false
        val external = !dev.isVirtual && (dev.sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD &&
            dev.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC
        if (!external) return false
        val gap = if (recLastEnd == 0L) 0L else (event.eventTime - recLastEnd).coerceAtLeast(0)
        recLastEnd = event.eventTime
        val ch = event.unicodeChar
        val txt = if (ch > 0 && !Character.isISOControl(ch)) String(Character.toChars(ch)) else ""
        MacroRuntime.recorded.value = MacroRuntime.recorded.value + MacroAction(ActionType.KEY, keyCode = event.keyCode, text = txt, delayMs = gap)
        MacroRuntime.log("บันทึกคีย์ ${KeyEvent.keyCodeToString(event.keyCode)} '$txt'")
        return false // ไม่ขัดขวางการทำงานปกติของแอป
    }

    private fun playKey(a: MacroAction): Boolean {
        when (a.keyCode) {
            KeyEvent.KEYCODE_BACK -> return performGlobalAction(GLOBAL_ACTION_BACK)
            KeyEvent.KEYCODE_HOME -> return performGlobalAction(GLOBAL_ACTION_HOME)
            KeyEvent.KEYCODE_APP_SWITCH -> return performGlobalAction(GLOBAL_ACTION_RECENTS)
        }
        val n = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val base = if (n.isShowingHintText) "" else (n.text?.toString() ?: "")
        val newText = when {
            a.keyCode == KeyEvent.KEYCODE_DEL -> base.dropLast(1)
            a.keyCode == KeyEvent.KEYCODE_ENTER -> base + "\n"
            a.text.isNotEmpty() -> base + a.text
            else -> return false
        }
        val b = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText) }
        return n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)
    }

    // ---------- Gesture ----------
    private suspend fun perform(a: MacroAction): Boolean = suspendCancellableCoroutine { c ->
        val p = Path().apply { moveTo(a.x, a.y); if (a.type == ActionType.SWIPE) lineTo(a.x2, a.y2) }
        val dur = when (a.type) {
            ActionType.LONG_PRESS -> max(a.durationMs, 600L)
            ActionType.SWIPE -> max(a.durationMs, 50L)
            else -> 50L
        }
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, dur)).build()
        val ok = dispatchGesture(g, object : GestureResultCallback() {
            override fun onCompleted(d: GestureDescription?) { if (c.isActive) c.resume(true) }
            override fun onCancelled(d: GestureDescription?) { if (c.isActive) c.resume(false) }
        }, null)
        if (!ok && c.isActive) c.resume(false)
    }

    // ---------- Detection ----------
    private fun decode(b64: String): Bitmap? = runCatching {
        val b = Base64.decode(b64, Base64.DEFAULT); BitmapFactory.decodeByteArray(b, 0, b.size)
    }.getOrNull()

    private var warnedSecure = false

    private suspend fun detect(a: MacroAction, cache: HashMap<Int, Bitmap>): FloatArray? {
        val isImg = a.type in ActionType.IMAGE
        var tpl: Bitmap? = null
        if (isImg) {
            tpl = cache[a.imageB64.hashCode()] ?: decode(a.imageB64)?.also { cache[a.imageB64.hashCode()] = it }
            if (tpl == null) { MacroRuntime.log("ภาพอ้างอิงเสียหาย/ว่างเปล่า", "E"); return null }
        }
        val roi = if (a.roiW > 0 && a.roiH > 0) intArrayOf(a.roiX.toInt(), a.roiY.toInt(), a.roiW.toInt(), a.roiH.toInt()) else null
        val end = SystemClock.elapsedRealtime() + a.timeoutMs
        while (true) {
            paused.first { !it }; currentCoroutineContext().ensureActive()
            val shot = ScreenCaptureService.capture()
            if (shot == null) { MacroRuntime.log("ยังไม่ได้เปิดการจับภาพหน้าจอ (ไปที่แท็บ Smart)", "W"); return null }
            if (!warnedSecure && Vision.isBlank(shot)) {
                warnedSecure = true
                MacroRuntime.log("หน้าจอนี้อาจบล็อกการจับภาพ (FLAG_SECURE) จึงตรวจจับภาพ/ข้อความไม่ได้", "W")
            }
            val hit = withContext(Dispatchers.Default) {
                if (isImg) Vision.find(shot, tpl!!, a.threshold, roi) else Ocr.find(shot, a.text, roi)
            }
            if (hit != null) return hit
            if (SystemClock.elapsedRealtime() >= end) return null
            delay(400)
        }
    }

    private fun target(g: Int, i: Int) = when { g == -1 -> i + 1; g == 0 -> STOP_INDEX; else -> g - 1 }

    // ---------- Playback ----------
    fun startPlayback(name: String, actions: List<MacroAction>, loops: Int, speed: Float, startDelayMs: Long = 1500) {
        stopPlayback()
        if (actions.isEmpty()) { MacroRuntime.log("Macro ว่างเปล่า", "W"); return }
        val sp = if (speed <= 0f) 1f else speed
        lastPlay = PlayArgs(name, actions, loops, speed)
        paused.value = false; warnedSecure = false
        if (controlView == null) showControls(name) else labelView?.text = name
        playJob = scope.launch {
            val startedAt = System.currentTimeMillis(); var status = "OK"
            val cache = HashMap<Int, Bitmap>()
            try {
                MacroRuntime.log("เริ่มเล่น '$name' (${actions.size} actions, loops=$loops, speed=$sp)")
                MacroRuntime.playState.value = PlayState(true, false, name, 0, actions.size, 0, loops)
                delay(startDelayMs) // ให้ผู้ใช้สลับไปหน้าเกม/แอป
                var loop = 0; var halt = false
                while (!halt && (loops <= 0 || loop < loops)) {
                    loop++
                    var i = 0; val counters = HashMap<Int, Int>()
                    while (!halt && i in actions.indices) {
                        paused.first { !it }; ensureActive()
                        val a = actions[i]
                        MacroRuntime.playState.value = PlayState(true, paused.value, name, i + 1, actions.size, loop, loops)
                        val d = (a.delayMs / sp).toLong(); if (d > 0) delay(d)
                        paused.first { !it }; ensureActive()
                        var next = i + 1
                        val tag = "[$loop:${i + 1}/${actions.size}] ${a.type}"
                        val needsApp = a.type != ActionType.WAIT && a.type != ActionType.STOP && a.type != ActionType.REPEAT
                        if (needsApp && isBlocked()) {
                            status = "BLOCKED"; halt = true
                            MacroRuntime.log("$tag: แอปนี้อยู่ในรายการห้ามควบคุม จึงหยุด Macro", "W")
                        } else when (a.type) {
                            ActionType.WAIT -> delay((a.durationMs / sp).toLong())
                            ActionType.TAP, ActionType.LONG_PRESS, ActionType.SWIPE -> {
                                var ok = false; var tries = 0
                                while (!ok && tries < 3) { ok = perform(a); tries++ }
                                MacroRuntime.log("$tag (${a.x.toInt()},${a.y.toInt()}) -> ${if (ok) "OK" else "FAIL"}", if (ok) "I" else "W")
                            }
                            ActionType.KEY -> {
                                val ok = playKey(a)
                                MacroRuntime.log("$tag ${KeyEvent.keyCodeToString(a.keyCode)} -> ${if (ok) "OK" else "ทำไม่ได้ (ไม่มีช่องกรอกที่โฟกัส/คีย์ไม่รองรับ)"}", if (ok) "I" else "W")
                            }
                            ActionType.STOP -> { MacroRuntime.log("$tag: หยุด Macro"); halt = true }
                            ActionType.REPEAT -> {
                                val c = counters[i] ?: 0
                                if (c < a.count && a.gotoFound >= 1) { counters[i] = c + 1; next = a.gotoFound - 1; MacroRuntime.log("$tag: วนครั้งที่ ${c + 1}/${a.count}") }
                                else counters.remove(i)
                            }
                            else -> {
                                val hit = detect(a, cache)
                                if (hit != null) {
                                    MacroRuntime.log("$tag: พบที่ (${hit[1].toInt()},${hit[2].toInt()})")
                                    if (a.tapOnFound) { perform(MacroAction(ActionType.TAP, hit[1], hit[2])); delay(150) }
                                    next = target(a.gotoFound, i)
                                } else {
                                    MacroRuntime.log("$tag: ไม่พบ", "W")
                                    if (a.gotoMissing == -1 && a.type.startsWith("FIND")) { status = "NOT_FOUND"; halt = true }
                                    else next = target(a.gotoMissing, i)
                                }
                            }
                        }
                        if (next == STOP_INDEX) halt = true else i = next
                        delay(10)
                    }
                }
                MacroRuntime.log("เล่นจบ '$name' ($status)")
            } catch (e: CancellationException) {
                status = "STOPPED"; MacroRuntime.log("หยุดการเล่น")
            } catch (e: Exception) {
                status = "ERROR"; MacroRuntime.log("ผิดพลาดระหว่างเล่น: ${e.message}", "E")
            } finally {
                cache.clear()
                lastResult = when (status) { "OK" -> "✅ เสร็จสิ้น"; "STOPPED" -> "⏹ หยุดแล้ว"; "NOT_FOUND" -> "⚠ ไม่พบเป้าหมาย"; "BLOCKED" -> "⛔ แอปถูกบล็อก"; else -> "❌ $status" }
                MacroRuntime.playState.value = PlayState()
                statusView?.text = lastResult
                val dur = System.currentTimeMillis() - startedAt; val st = status
                ioScope.launch { runCatching { AppDatabase.get(applicationContext).runDao().insert(RunEntity(macroName = name, startedAt = startedAt, durationMs = dur, status = st)) }.onFailure { Logger.e("บันทึกประวัติไม่สำเร็จ", it) } }
            }
        }
    }
    fun resumePlayback() { paused.value = false; MacroRuntime.playState.value = MacroRuntime.playState.value.copy(paused = false) }
    fun pausePlayback() { if (MacroRuntime.playState.value.running) { paused.value = true; MacroRuntime.playState.value = MacroRuntime.playState.value.copy(paused = true) } }
    fun stopPlayback() { playJob?.cancel(); playJob = null; paused.value = false }

    // ---------- Floating control ----------
    private fun showControls(name: String) {
        hideControls()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setBackgroundColor(0xE6202030.toInt()); setPadding(16, 8, 16, 8)
            gravity = Gravity.CENTER_VERTICAL
        }
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val label = TextView(this).apply { text = name; setTextColor(Color.WHITE); textSize = 12f; maxWidth = 300 }
        val status = TextView(this).apply { text = lastResult; setTextColor(0xFF9CB4FF.toInt()); textSize = 11f }
        info.addView(label); info.addView(status)
        fun btn(t: String, f: () -> Unit) = Button(this).apply { text = t; minWidth = 0; minimumWidth = 0; setPadding(18, 0, 18, 0); setOnClickListener { f() } }
        box.addView(info)
        box.addView(btn("▶") {
            if (MacroRuntime.playState.value.running) resumePlayback() else lastPlay?.let { startPlayback(it.name, it.actions, it.loops, it.speed, 500) }
        })
        box.addView(btn("⏸") { pausePlayback() })
        box.addView(btn("⏹") { stopPlayback() })
        box.addView(btn("✕") { stopPlayback(); hideControls() })
        wm.addView(box, overlayParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, Gravity.TOP or Gravity.END))
        controlView = box; labelView = label; statusView = status
        statusJob = scope.launch {
            MacroRuntime.playState.collect { s ->
                statusView?.text = if (s.running) "${s.index}/${s.total} • รอบ ${s.loop}/${if (s.loops <= 0) "∞" else s.loops}${if (s.paused) " ⏸ หยุดชั่วคราว" else " ▶ กำลังเล่น"}" else lastResult
            }
        }
    }
    private fun hideControls() {
        statusJob?.cancel(); statusJob = null
        controlView?.let { runCatching { wm.removeView(it) } }; controlView = null; labelView = null; statusView = null
    }

    // ---------- Recording ----------
    fun startRecording() {
        if (MacroRuntime.recording.value) return
        MacroRuntime.recorded.value = emptyList(); MacroRuntime.recording.value = true
        var dx = 0f; var dy = 0f; var downT = 0L; recLastEnd = 0L
        val v = View(this).apply { setBackgroundColor(0x11FF0000) }
        val params = overlayParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        v.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { dx = ev.rawX; dy = ev.rawY; downT = ev.eventTime }
                MotionEvent.ACTION_UP -> {
                    val dur = ev.eventTime - downT
                    val dist = hypot(ev.rawX - dx, ev.rawY - dy)
                    val gap = if (recLastEnd == 0L) 0L else (downT - recLastEnd).coerceAtLeast(0)
                    recLastEnd = ev.eventTime
                    val a = when {
                        dist > 25f -> MacroAction(ActionType.SWIPE, dx, dy, ev.rawX, ev.rawY, dur.coerceAtLeast(50), gap)
                        dur >= 500 -> MacroAction(ActionType.LONG_PRESS, dx, dy, durationMs = dur, delayMs = gap)
                        else -> MacroAction(ActionType.TAP, dx, dy, durationMs = 50, delayMs = gap)
                    }
                    MacroRuntime.recorded.value = MacroRuntime.recorded.value + a
                    MacroRuntime.log("บันทึก ${a.type} (${a.x.toInt()},${a.y.toInt()})")
                    passThrough(a)
                }
            }
            true
        }
        wm.addView(v, params); recOverlay = v; recParams = params
        val stop = Button(this).apply { text = "⏹ หยุดบันทึก"; setOnClickListener { stopRecording() } }
        wm.addView(stop, overlayParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, Gravity.TOP or Gravity.END))
        recStopBtn = stop
        MacroRuntime.log("เริ่มบันทึก (รองรับคีย์บอร์ดภายนอกด้วย)")
    }

    private fun passThrough(a: MacroAction) {
        val v = recOverlay ?: return; val p = recParams ?: return
        p.flags = p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        runCatching { wm.updateViewLayout(v, p) }
        scope.launch {
            perform(a)
            if (recOverlay != null) { p.flags = p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv(); runCatching { wm.updateViewLayout(v, p) } }
        }
    }

    fun stopRecording() {
        recOverlay?.let { runCatching { wm.removeView(it) } }; recOverlay = null
        recStopBtn?.let { runCatching { wm.removeView(it) } }; recStopBtn = null
        if (MacroRuntime.recording.value) MacroRuntime.log("หยุดบันทึก (${MacroRuntime.recorded.value.size} actions)")
        MacroRuntime.recording.value = false
    }

    // ---------- Crop reference image ----------
    private class CropView(ctx: Context, val bmp: Bitmap) : View(ctx) {
        var sel: RectF? = null
        private var sx = 0f; private var sy = 0f
        private val paint = Paint().apply { style = Paint.Style.STROKE; color = Color.GREEN; strokeWidth = 4f }
        override fun onDraw(c: Canvas) {
            c.drawBitmap(bmp, null, Rect(0, 0, width, height), null)
            sel?.let { c.drawRect(it, paint) }
        }
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { sx = e.x; sy = e.y; sel = RectF(sx, sy, sx, sy) }
                MotionEvent.ACTION_MOVE -> sel = RectF(min(sx, e.x), min(sy, e.y), max(sx, e.x), max(sy, e.y))
            }
            invalidate(); return true
        }
    }

    private fun closeCrop() { cropViews.forEach { v -> runCatching { wm.removeView(v) } }; cropViews = emptyList() }

    fun startCrop(delayMs: Long = 3000) {
        scope.launch {
            delay(delayMs)
            val shot = ScreenCaptureService.capture()
            if (shot == null) { MacroRuntime.log("ยังไม่ได้เปิดการจับภาพหน้าจอ", "W"); return@launch }
            if (Vision.isBlank(shot)) MacroRuntime.log("หน้าจอนี้อาจบล็อกการจับภาพ (FLAG_SECURE) ภาพที่ได้เป็นสีดำ", "W")
            closeCrop()
            val cv = CropView(this@MacroAccessibilityService, shot)
            wm.addView(cv, overlayParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS))
            val bar = LinearLayout(this@MacroAccessibilityService).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(0xE6202030.toInt()) }
            val ok = Button(this@MacroAccessibilityService).apply { text = "✔ ใช้ภาพนี้" }
            val cancel = Button(this@MacroAccessibilityService).apply { text = "✖ ยกเลิก" }
            bar.addView(ok); bar.addView(cancel)
            wm.addView(bar, overlayParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
            cropViews = listOf(cv, bar)
            cancel.setOnClickListener { closeCrop() }
            ok.setOnClickListener {
                val r = cv.sel
                if (r == null || cv.width == 0) { MacroRuntime.log("ยังไม่ได้เลือกพื้นที่", "W"); return@setOnClickListener }
                val kx = shot.width / cv.width.toFloat(); val ky = shot.height / cv.height.toFloat()
                val x = (r.left * kx).toInt().coerceIn(0, shot.width - 1); val y = (r.top * ky).toInt().coerceIn(0, shot.height - 1)
                val w = ((r.right - r.left) * kx).toInt().coerceAtMost(shot.width - x); val h = ((r.bottom - r.top) * ky).toInt().coerceAtMost(shot.height - y)
                if (w < 8 || h < 8) { MacroRuntime.log("พื้นที่เล็กเกินไป", "W"); return@setOnClickListener }
                val out = ByteArrayOutputStream()
                Bitmap.createBitmap(shot, x, y, w, h).compress(Bitmap.CompressFormat.PNG, 100, out)
                if (out.size() > 200_000) { MacroRuntime.log("ภาพใหญ่เกินไป (${out.size() / 1000}KB) เลือกพื้นที่เล็กลง", "W"); return@setOnClickListener }
                MacroRuntime.pendingCrop.value = Crop(Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP), x, y, w, h)
                MacroRuntime.log("สร้างภาพอ้างอิง ${w}x$h ที่ ($x,$y)")
                closeCrop()
            }
        }
    }

    fun testOcr(delayMs: Long = 3000) {
        scope.launch {
            delay(delayMs)
            val shot = ScreenCaptureService.capture()
            if (shot == null) { MacroRuntime.lastTest.value = "ยังไม่ได้เปิดการจับภาพหน้าจอ"; return@launch }
            if (Vision.isBlank(shot)) { MacroRuntime.lastTest.value = "⚠ หน้าจอนี้อาจบล็อกการจับภาพ (FLAG_SECURE) ภาพเป็นสีดำ"; return@launch }
            val t = withContext(Dispatchers.Default) { runCatching { Ocr.readAll(shot).text }.getOrElse { Logger.e("OCR error", it); "OCR error: ${it.message}" } }
            MacroRuntime.lastTest.value = "OCR: " + t.ifBlank { "(ไม่พบข้อความ)" }
        }
    }

    fun testFindImage(delayMs: Long = 3000) {
        scope.launch {
            val crop = MacroRuntime.pendingCrop.value
            if (crop == null) { MacroRuntime.lastTest.value = "ยังไม่มีภาพอ้างอิง (กด Crop ก่อน)"; return@launch }
            delay(delayMs)
            val shot = ScreenCaptureService.capture()
            val tpl = decode(crop.b64)
            if (shot == null || tpl == null) { MacroRuntime.lastTest.value = "จับภาพ/อ่านภาพอ้างอิงไม่ได้"; return@launch }
            if (Vision.isBlank(shot)) { MacroRuntime.lastTest.value = "⚠ หน้าจอนี้อาจบล็อกการจับภาพ (FLAG_SECURE) ภาพเป็นสีดำ"; return@launch }
            val hit = withContext(Dispatchers.Default) { Vision.find(shot, tpl, 0.0f, null) }
            MacroRuntime.lastTest.value = if (hit == null) "ไม่พบ" else "ความมั่นใจ ${"%.3f".format(hit[0])} ที่ (${hit[1].toInt()},${hit[2].toInt()})"
        }
    }
}
