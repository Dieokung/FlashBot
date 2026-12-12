package com.smartmacro.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smartmacro.app.data.*
import com.smartmacro.app.engine.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class MacroViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    private val dao = db.macroDao()
    private val gameDao = db.gameDao()
    val macros = dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val runs = db.runDao().observeRecent().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val games = gameDao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val errors = _errors.asSharedFlow()
    private val handler = CoroutineExceptionHandler { _, e ->
        Logger.e("VM error", e); _errors.tryEmit("เกิดข้อผิดพลาด: ${e.message}")
    }
    private fun launchSafe(block: suspend CoroutineScope.() -> Unit) = viewModelScope.launch(handler) { block() }

    init {
        launchSafe {
            if (dao.count() == 0) {
                val sample = listOf(
                    MacroAction(ActionType.SWIPE, 540f, 1500f, 540f, 600f, 400, 0),
                    MacroAction(ActionType.WAIT, durationMs = 1000),
                    MacroAction(ActionType.TAP, 540f, 1200f, delayMs = 300)
                )
                dao.insert(MacroEntity(name = "ตัวอย่าง: เลื่อนหน้าจอแล้วแตะ", game = "ทั่วไป", description = "ลากขึ้น รอ 1 วินาที แล้วแตะกลางจอ (ปรับพิกัดให้ตรงกับเครื่องคุณ)",
                    actionsJson = MacroAction.listToJson(sample), actionCount = sample.size))
                val smart = listOf(
                    MacroAction(ActionType.FIND_TEXT, text = "OK", timeoutMs = 10000, tapOnFound = true),
                    MacroAction(ActionType.STOP)
                )
                dao.insert(MacroEntity(name = "ตัวอย่าง Smart: รอข้อความ OK แล้วแตะ", game = "ทั่วไป", icon = "🧠", description = "ใช้ OCR รอสูงสุด 10 วินาทีจนเจอคำว่า OK แล้วแตะ (ต้องเปิดการจับภาพหน้าจอในแท็บ Smart)",
                    actionsJson = MacroAction.listToJson(smart), actionCount = smart.size))
                val rep = listOf(
                    MacroAction(ActionType.TAP, 540f, 1200f),
                    MacroAction(ActionType.WAIT, durationMs = 500),
                    MacroAction(ActionType.REPEAT, count = 4, gotoFound = 1)
                )
                dao.insert(MacroEntity(name = "ตัวอย่าง Loop: แตะซ้ำ 5 ครั้ง", game = "ทั่วไป", icon = "🔁", description = "แตะ รอ 0.5 วินาที แล้ววนกลับไปข้อ 1 อีก 4 ครั้ง",
                    actionsJson = MacroAction.listToJson(rep), actionCount = rep.size))
            }
        }
    }

    fun save(name: String, game: String, desc: String, icon: String, actions: List<MacroAction>) = launchSafe {
        dao.insert(MacroEntity(name = name, game = game, description = desc, icon = icon,
            actionsJson = MacroAction.listToJson(actions), actionCount = actions.size))
    }
    fun update(m: MacroEntity) = launchSafe { dao.update(m) }
    fun delete(m: MacroEntity) = launchSafe { dao.delete(m) }
    fun duplicate(m: MacroEntity) = launchSafe { dao.insert(m.copy(id = 0, name = m.name + " (สำเนา)", createdAt = System.currentTimeMillis())) }
    fun markPlayed(m: MacroEntity) = launchSafe { dao.update(m.copy(lastPlayedAt = System.currentTimeMillis())) }
    fun importJson(json: String, onError: (String) -> Unit) = launchSafe {
        try { dao.insert(MacroEntity.fromExportJson(json)) } catch (e: Exception) { Logger.e("import", e); onError("JSON ไม่ถูกต้อง: ${e.message}") }
    }
    suspend fun backupJson(): String = org.json.JSONArray().apply { dao.all().forEach { put(org.json.JSONObject(it.toExportJson())) } }.toString(2)
    fun restoreJson(json: String, onResult: (String) -> Unit) = launchSafe {
        try {
            val t = json.trim()
            val arr = if (t.startsWith("[")) org.json.JSONArray(t) else org.json.JSONArray().put(org.json.JSONObject(t))
            for (i in 0 until arr.length()) dao.insert(MacroEntity.fromExportJson(arr.getJSONObject(i).toString()))
            onResult("นำเข้าแล้ว ${arr.length()} macro")
        } catch (e: Exception) { Logger.e("restore", e); onResult("Restore ไม่สำเร็จ: ${e.message}") }
    }
    fun clearRuns() = launchSafe { db.runDao().clear() }
    fun saveGame(g: GameProfileEntity) = launchSafe { gameDao.upsert(g) }
    fun deleteGame(g: GameProfileEntity) = launchSafe { gameDao.delete(g) }

    /** ทดสอบการทำงานจริงของระบบหลัก: JSON, Room CRUD, Export/Import, OpenCV, Playback engine */
    suspend fun selfTest(): String {
        val sb = StringBuilder()
        fun ok(n: String, b: Boolean, extra: String = "") { sb.appendLine((if (b) "✅ " else "❌ ") + n + (if (extra.isNotBlank()) " — $extra" else "")) }
        val acts = listOf(MacroAction(ActionType.TAP, 10f, 20f), MacroAction(ActionType.SWIPE, 1f, 2f, 3f, 4f, 300, 50),
            MacroAction(ActionType.WAIT, durationMs = 100), MacroAction(ActionType.FIND_TEXT, text = "x", timeoutMs = 1000, gotoFound = 3, gotoMissing = 0),
            MacroAction(ActionType.KEY, keyCode = 29, text = "a"))
        try { ok("JSON round-trip", MacroAction.listFromJson(MacroAction.listToJson(acts)) == acts) } catch (e: Exception) { ok("JSON round-trip", false, e.message ?: "") }
        try {
            val id = dao.insert(MacroEntity(name = "__selftest__", game = "test", actionsJson = MacroAction.listToJson(acts), actionCount = acts.size))
            val m = dao.all().first { it.id == id }
            dao.update(m.copy(name = "__selftest2__", actionsJson = MacroAction.listToJson(acts.take(2)), actionCount = 2))
            val m2 = dao.all().first { it.id == id }
            val updated = m2.name == "__selftest2__" && m2.actions().size == 2
            val exp = MacroEntity.fromExportJson(m2.toExportJson())
            val exportOk = exp.name == m2.name && exp.actionCount == 2
            dao.delete(m2)
            ok("Room: insert/update/load/delete", updated && dao.all().none { it.id == id })
            ok("Export → Import JSON", exportOk)
        } catch (e: Exception) { ok("Room / Export", false, e.message ?: "") }
        val vis = withContext(Dispatchers.Default) {
            try {
                if (!Vision.ensure()) return@withContext "OpenCV โหลดไม่ได้"
                val screen = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888)
                val c = Canvas(screen); c.drawColor(Color.DKGRAY)
                val p = Paint(); val rnd = java.util.Random(7)
                repeat(40) { p.color = Color.rgb(rnd.nextInt(256), rnd.nextInt(256), rnd.nextInt(256)); val x = rnd.nextInt(340).toFloat(); val y = rnd.nextInt(540).toFloat(); c.drawRect(x, y, x + 20 + rnd.nextInt(40), y + 20 + rnd.nextInt(40), p) }
                val tpl = Bitmap.createBitmap(screen, 150, 250, 60, 60)
                val hit = Vision.find(screen, tpl, 0.9f, null, false)
                if (hit == null) "ไม่พบภาพที่ตัดจากตัวเอง" else if (Math.abs(hit[1] - 180f) < 3 && Math.abs(hit[2] - 280f) < 3) "OK" else "ตำแหน่งผิด (${hit[1]},${hit[2]})"
            } catch (e: Throwable) { "error: ${e.message}" }
        }
        ok("OpenCV template matching", vis == "OK", if (vis == "OK") "" else vis)
        val svc = MacroAccessibilityService.instance
        ok("Accessibility Service เปิดอยู่", svc != null, if (svc == null) "เปิดใน Settings ก่อนเพื่อทดสอบ Playback" else "")
        ok("Screen Capture เปิดอยู่ (ใช้กับ Smart)", ScreenCaptureService.instance != null, if (ScreenCaptureService.instance == null) "เปิดที่แท็บ Smart" else "")
        if (svc != null) {
            svc.startPlayback("__selftest__", listOf(MacroAction(ActionType.WAIT, durationMs = 300), MacroAction(ActionType.WAIT, durationMs = 100)), 2, 1f, 200)
            val done = withTimeoutOrNull(8000) {
                while (!MacroRuntime.playState.value.running) delay(50)
                while (MacroRuntime.playState.value.running) delay(50)
                true
            }
            ok("Playback engine (Start→Finish, 2 รอบ)", done == true)
        }
        Logger.i("SelfTest:\n$sb")
        return sb.toString()
    }
}
