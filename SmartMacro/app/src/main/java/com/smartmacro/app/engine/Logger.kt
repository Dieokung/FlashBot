package com.smartmacro.app.engine

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors

/** Logging ลงไฟล์ (หมุนไฟล์ที่ 512KB) + Logcat; error/crash เขียนแบบ synchronous */
object Logger {
    private var file: File? = null
    private val io = Executors.newSingleThreadExecutor()
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    fun init(ctx: Context) { file = File(ctx.filesDir, "macro.log") }

    private fun write(level: String, msg: String, sync: Boolean) {
        val f = file ?: return
        val line = "${fmt.format(Date())} $level $msg\n"
        val job = Runnable {
            try {
                if (f.length() > 512_000) { val old = File(f.parentFile, "macro.old.log"); old.delete(); f.renameTo(old) }
                f.appendText(line)
            } catch (_: Exception) {}
        }
        if (sync) job.run() else io.execute(job)
    }
    fun i(msg: String) { Log.i("SmartMacro", msg); write("I", msg, false) }
    fun w(msg: String) { Log.w("SmartMacro", msg); write("W", msg, false) }
    fun e(msg: String, t: Throwable? = null) {
        Log.e("SmartMacro", msg, t)
        write("E", msg + (t?.let { "\n" + Log.getStackTraceString(it) } ?: ""), true)
    }
    fun readTail(max: Int = 30000): String = try {
        val t = file?.readText() ?: ""; if (t.length > max) t.takeLast(max) else t
    } catch (_: Exception) { "" }
    fun clear() { try { file?.writeText("") } catch (_: Exception) {} }
}
