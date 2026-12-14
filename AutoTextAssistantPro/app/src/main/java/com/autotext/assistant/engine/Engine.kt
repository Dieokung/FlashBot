package com.autotext.assistant.engine

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.autotext.assistant.model.*
import com.autotext.assistant.service.TapService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Stats(val scans: Int = 0, val detected: Int = 0, val actions: Int = 0, val procMs: Long = 0, val ocr: Boolean = false, val image: Boolean = false)
data class RuleHit(val rule: Rule, val box: Bounds)
data class Analysis(val texts: List<Hit>, val rules: List<RuleHit>, val scores: Map<String, Double> = emptyMap())

object Engine {
    val running = MutableStateFlow(false)
    val status = MutableStateFlow("หยุดอยู่")
    val stats = MutableStateFlow(Stats())
    val logs = MutableStateFlow<List<String>>(emptyList())
    val lastFrame = MutableStateFlow<Bitmap?>(null)
    val lastBoxes = MutableStateFlow<List<Pair<Bounds, Boolean>>>(emptyList())

    private var app: Context? = null
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val tplCache = HashMap<String, Bitmap?>()

    fun init(ctx: Context) { app = ctx.applicationContext; Store.load(ctx) }

    fun log(msg: String) {
        val line = "${fmt.format(Date())}  $msg"
        logs.update { (listOf(line) + it).take(300) }
        try {
            val f = File(app?.filesDir ?: return, "history.log")
            if (f.exists() && f.length() > 512_000) f.delete()
            f.appendText(line + "\n")
        } catch (_: Exception) {}
    }

    fun loadHistory() {
        try {
            val f = File(app?.filesDir ?: return, "history.log")
            if (f.exists() && logs.value.isEmpty()) logs.value = f.readLines().takeLast(300).reversed()
        } catch (_: Exception) {}
    }

    fun clearLogs() {
        logs.value = emptyList()
        try { File(app?.filesDir ?: return, "history.log").delete() } catch (_: Exception) {}
    }

    private fun template(name: String): Bitmap? = tplCache.getOrPut(name) { app?.let { Store.loadTemplate(it, name) } }

    /** วิเคราะห์ภาพ 1 เฟรม — ใช้ทั้งโหมดจริงและ Test Mode (ไม่แตะหน้าจอ) */
    suspend fun analyze(frame: Bitmap, profile: Profile, loadTpl: (String) -> Bitmap?, extra: List<Hit>): Analysis {
        val scale = profile.mode.scale
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt().coerceAtLeast(1), (frame.height * scale).toInt().coerceAtLeast(1), true) else frame
        val active = profile.rules.filter { it.enabled }
        val ocrHits = if (active.any { it.texts.isNotEmpty() }) Ocr.read(scaled).map { Hit(it.text, it.box.scaled(1f / scale)) } else emptyList()
        val allText = ocrHits + extra
        val out = ArrayList<RuleHit>()
        val scores = HashMap<String, Double>()
        for (rule in active.sortedByDescending { it.priority }) {
            val imgs = HashMap<String, Bounds>()
            for (n in rule.images) {
                val t = loadTpl(n) ?: continue
                val ts = if (scale < 1f) Bitmap.createScaledBitmap(t, (t.width * scale).toInt().coerceAtLeast(1), (t.height * scale).toInt().coerceAtLeast(1), true) else t
                TemplateMatcher.find(scaled, ts, rule.imageThreshold, profile.mode != ScanMode.FAST)?.let { m ->
                    scores[n] = maxOf(scores[n] ?: 0.0, m.score)
                    if (m.score >= rule.imageThreshold) imgs[n] = m.box.scaled(1f / scale)
                }
            }
            Matcher.evaluate(rule, allText, imgs)?.let { out += RuleHit(rule, it) }
        }
        return Analysis(allText, out, scores)
    }

    fun requestStopFlag() { running.value = false }

    suspend fun run(grab: () -> Bitmap?) = coroutineScope {
        tplCache.clear()
        val cvOk = TemplateMatcher.ensureInit()
        if (!cvOk) log("คำเตือน: โหลด OpenCV ไม่สำเร็จ — การจับคู่รูปภาพจะไม่ทำงาน")
        running.value = true; status.value = "กำลังสแกน"; stats.value = Stats()
        log("เริ่มทำงาน โปรไฟล์: ${Store.active().name}")
        val startAt = SystemClock.elapsedRealtime()
        val lastScoreLog = HashMap<String, Long>(); val lastAct = HashMap<String, Long>(); val counts = HashMap<String, Int>(); val warned = HashSet<String>()
        var lastKey = ""; var lastTapAt = 0L; var errors = 0; var frame: Bitmap? = null

        while (isActive && running.value) {
            val t0 = SystemClock.elapsedRealtime()
            val profile = Store.active()
            if (profile.timeoutMs > 0 && t0 - startAt > profile.timeoutMs) { log("ครบเวลา Timeout — หยุดอัตโนมัติ"); break }
            try {
                grab()?.let { frame = it }
                val f = frame
                if (f == null) { status.value = "รอภาพหน้าจอ"; delay(300); continue }
                val a11y = TapService.instance?.collectTextHits() ?: emptyList()
                val res = analyze(f, profile, ::template, a11y)
                lastFrame.value = f
                val nowL = SystemClock.elapsedRealtime()
                for ((n, sc) in res.scores) {
                    if (nowL - (lastScoreLog[n] ?: -10_000L) > 3000) { lastScoreLog[n] = nowL; log("ภาพ '$n' คะแนนตรงกันสูงสุด ${"%.2f".format(sc)}") }
                }
                lastBoxes.value = res.texts.map { it.box to false } + res.rules.map { it.box to true }
                status.value = "กำลังสแกน"
                for (rh in res.rules) {
                    val r = rh.rule
                    if (r.texts.any { Matcher.isBlocked(it) }) {
                        if (warned.add(r.id)) log("ข้ามกฎ '${r.name}': เกี่ยวกับการชำระเงิน/ยืนยันคำสั่งซื้อ ถูกบล็อกเพื่อความปลอดภัย")
                        continue
                    }
                    val now = SystemClock.elapsedRealtime()
                    if (now - (lastAct[r.id] ?: -1_000_000L) < r.cooldownMs) continue
                    if (r.repeatLimit > 0 && (counts[r.id] ?: 0) >= r.repeatLimit) continue
                    val key = "${rh.box.cx / 20},${rh.box.cy / 20}"
                    if (key == lastKey && now - lastTapAt < 1500) continue // กันแตะซ้ำ
                    if (!r.tap) { log("พบเป้าหมาย: ${r.name}"); lastAct[r.id] = now; continue }
                    delay(r.delayMs)
                    val svc = TapService.instance
                    if (svc == null) { log("Accessibility Service ไม่ทำงาน — หยุด"); running.value = false; break }
                    val ok = svc.tap(rh.box.cx.toFloat(), rh.box.cy.toFloat())
                    lastAct[r.id] = SystemClock.elapsedRealtime(); lastKey = key; lastTapAt = lastAct[r.id]!!
                    if (ok) {
                        counts[r.id] = (counts[r.id] ?: 0) + 1
                        stats.update { it.copy(actions = it.actions + 1) }
                        log("แตะ '${r.name}' ที่ (${rh.box.cx}, ${rh.box.cy})")
                    } else log("แตะไม่สำเร็จ: ${r.name}")
                }
                val proc = SystemClock.elapsedRealtime() - t0
                stats.update { it.copy(scans = it.scans + 1, detected = res.rules.size, procMs = proc, ocr = profile.rules.any { r -> r.enabled && r.texts.isNotEmpty() }, image = cvOk && profile.rules.any { r -> r.enabled && r.images.isNotEmpty() }) }
                errors = 0
                delay((profile.mode.intervalMs - proc).coerceAtLeast(50))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errors++
                log("ข้อผิดพลาด: ${e.message}")
                status.value = "กู้คืนจากข้อผิดพลาด"
                if (errors >= 5) { log("ผิดพลาดต่อเนื่อง 5 ครั้ง — หยุดการทำงาน"); break }
                delay(1000)
            }
        }
        running.value = false; status.value = "หยุดอยู่"; log("หยุดทำงาน")
    }
}
