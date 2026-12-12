package com.flashbot.app

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings

/**
 * สถานะกลางของโหมดกดซื้ออัตโนมัติ
 * - arm() ถูกเรียกตอน FlashBot เปิดหน้าสินค้า (ProductLauncher.open และ AlarmReceiver)
 * - AutoBuyService จะกดก็ต่อเมื่อ isArmed() เท่านั้น
 */
object AutoBuy {
    /** กดได้นานสุดกี่ ms หลังเปิดหน้าสินค้า */
    const val WINDOW_MS = 60_000L
    /** กดได้สูงสุดกี่ครั้งต่อรอบ */
    const val MAX_CLICKS = 8

    private const val PREFS = "autobuy"
    private const val KEY_ENABLED = "enabled"

    @Volatile private var armedUntil = 0L
    @Volatile var clicks = 0
    @Volatile var lastClickAt = 0L

    fun isEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(ctx: Context, v: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, v).apply()
        if (!v) disarm()
    }

    fun arm(ctx: Context) {
        if (!isEnabled(ctx)) return
        armedUntil = SystemClock.elapsedRealtime() + WINDOW_MS
        clicks = 0
        lastClickAt = 0L
    }

    fun disarm() { armedUntil = 0L }

    fun isArmed(): Boolean =
        SystemClock.elapsedRealtime() < armedUntil && clicks < MAX_CLICKS

    fun isServiceEnabled(ctx: Context): Boolean {
        val v = Settings.Secure.getString(
            ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return v.contains("${ctx.packageName}/${AutoBuyService::class.java.name}")
    }

    fun openAccessibilitySettings(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
