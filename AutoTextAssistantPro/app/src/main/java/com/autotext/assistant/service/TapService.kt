package com.autotext.assistant.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.autotext.assistant.model.Bounds
import com.autotext.assistant.model.Hit
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class TapService : AccessibilityService() {
    companion object { @Volatile var instance: TapService? = null }

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: android.content.Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onDestroy() { instance = null; super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    suspend fun tap(x: Float, y: Float): Boolean = suspendCancellableCoroutine { cont ->
        val path = Path().apply { moveTo(x, y) }
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 60)).build()
        val accepted = dispatchGesture(g, object : GestureResultCallback() {
            override fun onCompleted(d: GestureDescription?) { if (cont.isActive) cont.resume(true) }
            override fun onCancelled(d: GestureDescription?) { if (cont.isActive) cont.resume(false) }
        }, null)
        if (!accepted && cont.isActive) cont.resume(false)
    }

    /** อ่านข้อความจาก UI tree (รองรับภาษาไทยในแอปที่เปิดเผยข้อความ) — ข้ามช่องรหัสผ่าน และเก็บในหน่วยความจำชั่วคราวเท่านั้น */
    fun collectTextHits(): List<Hit> {
        val root = rootInActiveWindow ?: return emptyList()
        val out = ArrayList<Hit>()
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 40 || out.size > 500) return
            if (!n.isPassword) {
                val t = (n.text ?: n.contentDescription)?.toString()
                if (!t.isNullOrBlank()) {
                    val r = Rect(); n.getBoundsInScreen(r)
                    if (r.width() > 0 && r.height() > 0) out += Hit(t, Bounds(r.left, r.top, r.right, r.bottom))
                }
                for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
            }
        }
        walk(root, 0)
        return out
    }
}
