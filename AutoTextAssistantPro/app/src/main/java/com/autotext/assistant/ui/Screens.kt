package com.autotext.assistant.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Debug
import android.os.Process
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.autotext.assistant.engine.Engine
import com.autotext.assistant.engine.Store
import com.autotext.assistant.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.autotext.assistant.service.TapService

private val Neon = Color(0xFF39FF14)
private val Scheme = darkColorScheme(
    primary = Neon, onPrimary = Color.Black, secondary = Neon,
    background = Color(0xFF101214), surface = Color(0xFF1A1D20), surfaceVariant = Color(0xFF23272B),
    onBackground = Color(0xFFE6E6E6), onSurface = Color(0xFFE6E6E6), onSurfaceVariant = Color(0xFFB0B0B0),
    error = Color(0xFFFF5252),
)

private val TABS = listOf("Dashboard", "Recognition", "Image Library", "Rule Editor", "Profiles", "Logs", "Settings")

@Composable
fun AppRoot(onStart: () -> Unit, onStop: () -> Unit, onOpenA11y: () -> Unit) {
    MaterialTheme(colorScheme = Scheme) {
        var tab by remember { mutableIntStateOf(0) }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.statusBarsPadding().navigationBarsPadding()) {
                ScrollableTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface, edgePadding = 8.dp) {
                    TABS.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
                }
                Box(Modifier.weight(1f).padding(12.dp)) {
                    when (tab) {
                        0 -> Dashboard(onStart, onStop, onOpenA11y)
                        1 -> Recognition()
                        2 -> ImageLibrary()
                        3 -> RuleEditor()
                        4 -> Profiles()
                        5 -> Logs()
                        else -> SettingsScreen(onOpenA11y)
                    }
                }
            }
        }
    }
}

@Composable
private fun activeProfile(): Profile {
    val ps by Store.profiles.collectAsState(); val id by Store.activeId.collectAsState()
    return ps.firstOrNull { it.id == id } ?: ps.first()
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = Neon, style = MaterialTheme.typography.titleSmall); content()
        }
    }
}

@Composable
fun FramePreview(bmp: Bitmap, boxes: List<Pair<Bounds, Boolean>>) {
    Box(Modifier.fillMaxWidth().aspectRatio(bmp.width.toFloat() / bmp.height).background(Color.Black)) {
        Image(bmp.asImageBitmap(), null, Modifier.matchParentSize())
        Canvas(Modifier.matchParentSize()) {
            val k = size.width / bmp.width
            boxes.forEach { (b, matched) ->
                drawRect(if (matched) Neon else Color(0xFF00B8D4), Offset(b.l * k, b.t * k), Size((b.r - b.l) * k, (b.b - b.t) * k), style = Stroke(if (matched) 4f else 1.5f))
            }
        }
    }
}

@Composable
fun Dashboard(onStart: () -> Unit, onStop: () -> Unit, onOpenA11y: () -> Unit) {
    val ctx = LocalContext.current
    val running by Engine.running.collectAsState(); val status by Engine.status.collectAsState()
    val st by Engine.stats.collectAsState(); val frame by Engine.lastFrame.collectAsState(); val boxes by Engine.lastBoxes.collectAsState()
    val logs by Engine.logs.collectAsState(); val profile = activeProfile()
    var cpu by remember { mutableFloatStateOf(0f) }; var ram by remember { mutableLongStateOf(0L) }; var a11y by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        var lc = Process.getElapsedCpuTime(); var lt = SystemClock.elapsedRealtime(); val cores = Runtime.getRuntime().availableProcessors()
        while (true) {
            delay(1000)
            val c = Process.getElapsedCpuTime(); val t = SystemClock.elapsedRealtime()
            cpu = ((c - lc) * 100f / ((t - lt).coerceAtLeast(1) * cores)).coerceIn(0f, 100f); lc = c; lt = t
            val mi = Debug.MemoryInfo(); Debug.getMemoryInfo(mi); ram = mi.totalPss / 1024L
            a11y = TapService.instance != null
        }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            SectionCard("Scanner — ${profile.name}") {
                Text("สถานะ: $status")
                Text("Accessibility: ${if (a11y) "เปิดอยู่" else "ยังไม่เปิด"}", color = if (a11y) Neon else MaterialTheme.colorScheme.error)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onStart, enabled = !running) { Text("Start") }
                    Button(onClick = onStop, enabled = running, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Stop / Emergency") }
                }
                if (!a11y) OutlinedButton(onClick = onOpenA11y) { Text("เปิดการตั้งค่า Accessibility") }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScanMode.values().forEach { m ->
                        FilterChip(selected = profile.mode == m, onClick = { Store.update(ctx, profile.copy(mode = m)) }, label = { Text(m.name) })
                    }
                }
            }
        }
        item {
            SectionCard("Real-time") {
                Text("OCR: ${if (st.ocr) "ใช้งาน" else "ไม่ได้ใช้"}   |   Image Recognition: ${if (st.image) "ใช้งาน" else "ไม่ได้ใช้"}")
                Text("เป้าหมายที่ตรวจพบ: ${st.detected}   |   Actions: ${st.actions}   |   สแกน: ${st.scans}")
                Text("Processing: ${st.procMs} ms   |   CPU: ${"%.0f".format(cpu)}%   |   RAM: $ram MB")
            }
        }
        item {
            SectionCard("Live Preview (เขียว = ตรงกฎ, ฟ้า = ข้อความที่อ่านได้)") {
                frame?.let { FramePreview(it, boxes) } ?: Text("ยังไม่มีภาพ — กด Start", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { SectionCard("Activity Logs") { logs.take(8).forEach { Text(it, style = MaterialTheme.typography.bodySmall) } } }
    }
}

private fun decode(ctx: Context, uri: Uri): Bitmap? = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }

@Composable
fun Recognition() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var boxes by remember { mutableStateOf<List<Pair<Bounds, Boolean>>>(emptyList()) }
    var info by remember { mutableStateOf("เลือกภาพ Screenshot เพื่อทดสอบกฎ (Test Mode — ไม่แตะหน้าจอจริง)") }
    var busy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val b = withContext(Dispatchers.IO) { decode(ctx, uri) }
                if (b == null) { info = "เปิดภาพไม่สำเร็จ" } else {
                    bmp = b
                    val r = withContext(Dispatchers.Default) { Engine.analyze(b, Store.active(), { Store.loadTemplate(ctx, it) }, emptyList()) }
                    boxes = r.texts.map { it.box to false } + r.rules.map { it.box to true }
                    info = "ข้อความที่อ่านได้ ${r.texts.size} รายการ | กฎที่ตรงเงื่อนไข: ${r.rules.joinToString { it.rule.name }.ifEmpty { "ไม่มี" }}" +
                        r.scores.entries.joinToString(separator = "") { "\nภาพ ${it.key}: คะแนน ${"%.2f".format(it.value)}" }
                }
            } catch (e: Exception) { info = "ผิดพลาด: ${e.message}" }
            busy = false
        }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Button(onClick = { picker.launch("image/*") }, enabled = !busy) { Text(if (busy) "กำลังวิเคราะห์..." else "เลือก Screenshot") } }
        item { Text(info) }
        item { bmp?.let { FramePreview(it, boxes) } }
        item { Text("หมายเหตุ: OCR ภาษาไทยของ ML Kit ไม่รองรับ — ใน Test Mode จึงอ่านได้เฉพาะอังกฤษ (ตอนใช้งานจริงจะอ่านข้อความไทยจาก UI ผ่าน Accessibility ได้ในแอปที่เปิดเผยข้อความ)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
fun ImageLibrary() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val names by Store.templates.collectAsState()
    val live by Engine.lastFrame.collectAsState()
    var pending by remember { mutableStateOf<Bitmap?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val b = withContext(Dispatchers.IO) { decode(ctx, uri) }
            if (b != null) pending = b else Engine.log("เปิดภาพต้นแบบไม่สำเร็จ")
        }
    }
    pending?.let { src ->
        CropDialog(src, onDone = { c ->
            pending = null
            scope.launch(Dispatchers.IO) { Store.saveTemplate(ctx, c, "img_${System.currentTimeMillis()}") }
        }, onCancel = { pending = null })
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { picker.launch("image/*") }) { Text("เพิ่มจาก Gallery") }
            OutlinedButton(onClick = { pending = live }, enabled = live != null) { Text("ตัดจากเฟรมล่าสุด") }
        }
        Text("เลือกภาพแล้วลากกรอบคลุมเฉพาะปุ่ม/ไอคอนในเกม — ใช้ภาพจากเครื่องเดียวกัน/ความละเอียดเดียวกับตอนเล่นจะแม่นที่สุด (\"ตัดจากเฟรมล่าสุด\" ใช้ได้หลังกด Start แล้วสลับไปเกมสักครู่)", style = MaterialTheme.typography.bodySmall)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(names) { n ->
                val bmp = remember(n) { Store.loadTemplate(ctx, n) }
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        bmp?.let { Image(it.asImageBitmap(), null, Modifier.size(64.dp)) }
                        Text(n, Modifier.weight(1f)); TextButton(onClick = { Store.deleteTemplate(ctx, n) }) { Text("ลบ") }
                    }
                }
            }
        }
    }
}

@Composable
private fun NumField(label: String, v: String, decimal: Boolean = false, on: (String) -> Unit) =
    OutlinedTextField(v, on, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number))

@Composable
fun RuleDialog(init: Rule, templates: List<String>, onSave: (Rule) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(init.name) }
    var texts by remember { mutableStateOf(init.texts.joinToString("\n")) }
    var imgs by remember { mutableStateOf(init.images.toSet()) }
    var mode by remember { mutableStateOf(init.matchMode) }
    var logic by remember { mutableStateOf(init.logic) }
    var prio by remember { mutableStateOf(init.priority.toString()) }
    var delayMs by remember { mutableStateOf(init.delayMs.toString()) }
    var cool by remember { mutableStateOf(init.cooldownMs.toString()) }
    var rep by remember { mutableStateOf(init.repeatLimit.toString()) }
    var thr by remember { mutableStateOf(init.imageThreshold.toString()) }
    var tap by remember { mutableStateOf(init.tap) }
    var enabled by remember { mutableStateOf(init.enabled) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("แก้ไขกฎ") },
        confirmButton = {
            TextButton(onClick = {
                onSave(init.copy(
                    name = name.ifBlank { "กฎ" }, enabled = enabled, tap = tap, matchMode = mode, logic = logic,
                    texts = texts.lines().map { it.trim() }.filter { it.isNotEmpty() }, images = imgs.toList(),
                    priority = prio.toIntOrNull() ?: 0, delayMs = delayMs.toLongOrNull() ?: 300, cooldownMs = cool.toLongOrNull() ?: 2000,
                    repeatLimit = rep.toIntOrNull() ?: 0, imageThreshold = (thr.toDoubleOrNull() ?: 0.8).coerceIn(0.5, 0.99),
                ))
            }) { Text("บันทึก") }
        },
        dismissButton = { Row { TextButton(onClick = onDelete) { Text("ลบ") }; TextButton(onClick = onDismiss) { Text("ยกเลิก") } } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("ชื่อกฎ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(texts, { texts = it }, label = { Text("ข้อความเป้าหมาย (บรรทัดละ 1 รายการ)") }, modifier = Modifier.fillMaxWidth())
                Text("ภาพต้นแบบ (จาก Image Library)")
                if (templates.isEmpty()) Text("ยังไม่มีภาพ", style = MaterialTheme.typography.bodySmall)
                templates.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(t in imgs, { c -> imgs = if (c) imgs + t else imgs - t }); Text(t, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MatchMode.values().forEach { m -> FilterChip(mode == m, { mode = m }, { Text(m.name) }) }
                    Logic.values().forEach { l -> FilterChip(logic == l, { logic = l }, { Text(l.name) }) }
                }
                NumField("Priority (สูง = ทำก่อน)", prio) { prio = it }
                NumField("Delay ก่อนแตะ (ms)", delayMs) { delayMs = it }
                NumField("Cooldown (ms)", cool) { cool = it }
                NumField("Repeat Limit (0 = ไม่จำกัด)", rep) { rep = it }
                NumField("Image threshold (0.5–0.99)", thr, true) { thr = it }
                Row(verticalAlignment = Alignment.CenterVertically) { Switch(tap, { tap = it }); Spacer(Modifier.width(8.dp)); Text(if (tap) "แตะเมื่อพบ" else "แค่ตรวจจับ (ไม่แตะ)") }
                Row(verticalAlignment = Alignment.CenterVertically) { Switch(enabled, { enabled = it }); Spacer(Modifier.width(8.dp)); Text(if (enabled) "เปิดใช้งาน" else "ปิดอยู่") }
            }
        },
    )
}

@Composable
fun RuleEditor() {
    val ctx = LocalContext.current; val p = activeProfile(); val tpls by Store.templates.collectAsState()
    var editing by remember { mutableStateOf<Rule?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = { editing = Rule() }) { Text("เพิ่มกฎ") }
        Text("โปรไฟล์: ${p.name} — กฎเรียงตาม Priority; กฎที่เกี่ยวกับการชำระเงิน/สั่งซื้อจะถูกบล็อกเสมอ", style = MaterialTheme.typography.bodySmall)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(p.rules.sortedByDescending { it.priority }) { r ->
                Card(Modifier.fillMaxWidth().clickable { editing = r }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(r.name + if (r.enabled) "" else " (ปิด)", color = Neon)
                        Text("P${r.priority} • ${r.logic} • ${r.matchMode} • ข้อความ ${r.texts.size} • ภาพ ${r.images.size}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    editing?.let { r ->
        RuleDialog(r, tpls, onSave = { n ->
            val exists = p.rules.any { it.id == n.id }
            Store.update(ctx, p.copy(rules = if (exists) p.rules.map { if (it.id == n.id) n else it } else p.rules + n)); editing = null
        }, onDelete = { Store.update(ctx, p.copy(rules = p.rules.filter { it.id != r.id })); editing = null }, onDismiss = { editing = null })
    }
}

@Composable
fun Profiles() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val ps by Store.profiles.collectAsState(); val active by Store.activeId.collectAsState()
    var newName by remember { mutableStateOf("") }; var msg by remember { mutableStateOf("") }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            try { ctx.contentResolver.openOutputStream(uri)?.use { it.write(Store.exportJson().toByteArray()) }; msg = "ส่งออกสำเร็จ" } catch (e: Exception) { msg = "ส่งออกไม่สำเร็จ: ${e.message}" }
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            val s = try { ctx.contentResolver.openInputStream(uri)?.use { String(it.readBytes()) } } catch (e: Exception) { null }
            val n = if (s == null) -1 else Store.importJson(ctx, s)
            msg = if (n >= 0) "นำเข้า $n โปรไฟล์" else "ไฟล์ JSON ไม่ถูกต้อง"
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(newName, { newName = it }, label = { Text("ชื่อโปรไฟล์ใหม่") }, singleLine = true, modifier = Modifier.weight(1f))
            Button(onClick = { if (newName.isNotBlank()) { Store.add(ctx, Profile(name = newName.trim())); newName = "" } }) { Text("เพิ่ม") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { export.launch("auto_text_profiles.json") }) { Text("Export JSON") }
            OutlinedButton(onClick = { import.launch(arrayOf("application/json", "text/*", "*/*")) }) { Text("Import JSON") }
        }
        if (msg.isNotEmpty()) Text(msg)
        Text("หมายเหตุ: JSON ไม่รวมไฟล์ภาพต้นแบบ — ต้องเพิ่มภาพใน Image Library ของเครื่องปลายทางเอง", style = MaterialTheme.typography.bodySmall)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ps) { p ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(p.id == active, { Store.setActive(ctx, p.id) })
                        Column(Modifier.weight(1f)) { Text(p.name); Text("${p.rules.size} กฎ • ${p.mode}", style = MaterialTheme.typography.bodySmall) }
                        if (ps.size > 1) TextButton(onClick = { Store.remove(ctx, p.id) }) { Text("ลบ") }
                    }
                }
            }
        }
    }
}

@Composable
fun Logs() {
    val logs by Engine.logs.collectAsState()
    LazyColumn { items(logs) { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) } }
}

@Composable
fun SettingsScreen(onOpenA11y: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        Button(onClick = onOpenA11y) { Text("เปิดการตั้งค่า Accessibility") }
        OutlinedButton(onClick = { Engine.clearLogs() }) { Text("ล้างประวัติการทำงาน") }
        SectionCard("ความเป็นส่วนตัวและข้อจำกัด") {
            Text("• ภาพหน้าจอประมวลผลในหน่วยความจำ ไม่บันทึกลงเครื่อง ไม่ส่งออกอินเทอร์เน็ต", style = MaterialTheme.typography.bodySmall)
            Text("• ข้ามช่องรหัสผ่านเมื่ออ่าน UI", style = MaterialTheme.typography.bodySmall)
            Text("• ไม่แตะข้อความเกี่ยวกับชำระเงิน/ยืนยันสั่งซื้อ และไม่หลบเลี่ยง CAPTCHA", style = MaterialTheme.typography.bodySmall)
            Text("• OCR ของ ML Kit รองรับอังกฤษ (Latin) เท่านั้น ภาษาไทยอ่านผ่าน UI tree ของ Accessibility", style = MaterialTheme.typography.bodySmall)
            Text("• บางแอป (เกม/แอปธนาคาร) บล็อกการจับภาพหรือการแตะ จะใช้งานไม่ได้", style = MaterialTheme.typography.bodySmall)
        }
    }
}
