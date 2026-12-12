package com.smartmacro.app.engine

import android.content.Context

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    /** แอป/เกมที่ผู้ใช้ไม่ต้องการให้ Macro ควบคุม (package name คั่นด้วย ,) */
    fun blockedText(c: Context): String = sp(c).getString("blocked", "") ?: ""
    fun blocked(c: Context): Set<String> = blockedText(c).split(",", "\n").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    fun setBlocked(c: Context, s: String) { sp(c).edit().putString("blocked", s).apply() }
}
