package com.smartmacro.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartmacro.app.data.*
import com.smartmacro.app.engine.MacroAccessibilityService
import com.smartmacro.app.engine.MacroRuntime
import com.smartmacro.app.engine.ScreenCaptureService
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun DashboardScreen(vm: MacroViewModel, go: (Int) -> Unit) {
    val ctx = LocalContext.current
    val all by vm.macros.collectAsStateWithLifecycle()
    val runs by vm.runs.collectAsStateWithLifecycle()
    val ps by MacroRuntime.playState.collectAsStateWithLifecycle()
    var a11y by remember { mutableStateOf(false) }; var cap by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { a11y = MacroAccessibilityService.instance != null; cap = ScreenCaptureService.instance != null; delay(1000) } }
    val df = remember { SimpleDateFormat("d MMM HH:mm", Locale("th")) }
    val recent = all.filter { it.lastPlayedAt > 0 }.sortedByDescending { it.lastPlayedAt }.take(3)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
        item { Text("Dashboard", style = MaterialTheme.typography.titleLarge) }
        item {
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                Text("📚 ${all.size} Macro • ★ ${all.count { it.favorite }} Favorite • 🎮 ${all.map { it.game }.filter { it.isNotBlank() }.distinct().size} เกม/แอป")
                Text(if (a11y) "✅ Accessibility: เปิดอยู่" else "❌ Accessibility: ยังไม่เปิด → ไปแท็บ Settings")
                Text(if (cap) "✅ Screen Capture: เปิดอยู่" else "⚪ Screen Capture: ปิด (ต้องใช้เฉพาะ Smart)")
                if (ps.running) Text("▶ กำลังเล่น: ${ps.name} ${ps.index}/${ps.total}")
            } }
        }
        item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ go(2) }) { Text("⏺ บันทึกใหม่") }
            OutlinedButton({ go(3) }) { Text("🧠 Smart") }
            OutlinedButton({ go(1) }) { Text("📚 Library") }
            OutlinedButton({ go(5) }) { Text("🎮 Games") }
        } }
        item { Text("เล่นล่าสุด", style = MaterialTheme.typography.titleMedium) }
        if (recent.isEmpty()) item { Text("ยังไม่เคยเล่น Macro — ไปที่ Library แล้วกด Play", style = MaterialTheme.typography.bodySmall) }
        items(recent, key = { it.id }) { m ->
            Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("${m.icon} ${m.name}"); Text("${m.game} • ${m.actionCount} actions • ${df.format(Date(m.lastPlayedAt))}", style = MaterialTheme.typography.bodySmall) }
                Button({ playMacro(ctx, vm, m) }) { Text("▶") }
            } }
        }
        item { Text("ประวัติล่าสุด", style = MaterialTheme.typography.titleMedium) }
        items(runs.take(3), key = { "r${it.id}" }) { r -> Text("${df.format(Date(r.startedAt))} • ${r.macroName} • ${r.status} • ${r.durationMs / 1000}s", style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
fun LibraryScreen(vm: MacroViewModel) {
    val ctx = LocalContext.current
    val all by vm.macros.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    var favOnly by remember { mutableStateOf(false) }
    var recentOnly by remember { mutableStateOf(false) }
    var gameFilter by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<MacroEntity?>(null) }
    var pasting by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<MacroEntity?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val m = pendingExport; pendingExport = null
        if (uri != null && m != null) toast(ctx, if (writeText(ctx, uri, m.toExportJson())) "บันทึกไฟล์แล้ว" else "บันทึกไฟล์ไม่สำเร็จ")
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { val t = readText(ctx, uri); if (t == null) toast(ctx, "อ่านไฟล์ไม่สำเร็จ") else vm.restoreJson(t) { toast(ctx, it) } }
    }
    val games = all.map { it.game }.filter { it.isNotBlank() }.distinct()
    val list = all.filter { (!favOnly || it.favorite) && (!recentOnly || it.lastPlayedAt > 0) && (gameFilter == null || it.game == gameFilter) &&
        (q.isBlank() || it.name.contains(q, true) || it.game.contains(q, true)) }
        .let { if (recentOnly) it.sortedByDescending { m -> m.lastPlayedAt } else it }
    val df = remember { SimpleDateFormat("d MMM yyyy HH:mm", Locale("th")) }

    Column {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), label = { Text("ค้นหา Macro / เกม") }, singleLine = true)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(favOnly, { favOnly = !favOnly }, { Text("★ Favorite") })
            FilterChip(recentOnly, { recentOnly = !recentOnly }, { Text("Recent") })
            AssistChip({ importLauncher.launch(arrayOf("*/*")) }, { Text("Import ไฟล์") })
            AssistChip({ pasting = true }, { Text("วาง JSON") })
            games.forEach { g -> FilterChip(gameFilter == g, { gameFilter = if (gameFilter == g) null else g }, { Text("🎮 $g") }) }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
            items(list, key = { it.id }) { m ->
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                    Text("${m.icon} ${m.name}", style = MaterialTheme.typography.titleMedium)
                    Text("${m.game.ifBlank { "-" }} • ${m.actionCount} actions • ${df.format(Date(m.createdAt))}", style = MaterialTheme.typography.bodySmall)
                    if (m.description.isNotBlank()) Text(m.description, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { playMacro(ctx, vm, m) }) { Text("▶ Play") }
                        TextButton({ vm.update(m.copy(favorite = !m.favorite)) }) { Text(if (m.favorite) "★" else "☆") }
                        TextButton({ editing = m }) { Text("Edit") }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton({ vm.duplicate(m) }) { Text("Duplicate") }
                        TextButton({ pendingExport = m; exportLauncher.launch("${m.name}.json") }) { Text("Export ไฟล์") }
                        TextButton({ ctx.share(m.toExportJson()) }) { Text("Share") }
                        TextButton({ vm.delete(m) }) { Text("Delete", color = Color(0xFFFF6B6B)) }
                    }
                } }
            }
        }
    }
    editing?.let { m -> EditorDialog(m, { editing = null }) { vm.update(it); editing = null } }
    if (pasting) TextInputDialog("วาง JSON ของ Macro", "", { pasting = false }) { vm.restoreJson(it) { r -> toast(ctx, r) }; pasting = false }
}

@Composable
fun EditorScreen(vm: MacroViewModel) {
    val all by vm.macros.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<MacroEntity?>(null) }
    Column {
        Text("Macro Editor", style = MaterialTheme.typography.titleLarge)
        Text("เลือก Macro เพื่อแก้ชื่อ/ไอคอน/คำสั่ง (Tap, Swipe, Long Press, Wait, Find Image/Text, If, Repeat, Key, Stop)", style = MaterialTheme.typography.bodySmall)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(all, key = { it.id }) { m ->
                Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("${m.icon} ${m.name}"); Text("${m.game.ifBlank { "-" }} • ${m.actionCount} actions", style = MaterialTheme.typography.bodySmall) }
                    Button({ editing = m }) { Text("Edit") }
                } }
            }
        }
    }
    editing?.let { m -> EditorDialog(m, { editing = null }) { vm.update(it); editing = null } }
}

@Composable
fun TextInputDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var t by remember { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth()) },
        confirmButton = { TextButton({ if (t.isNotBlank()) onOk(t) }) { Text("OK") } }, dismissButton = { TextButton(onDismiss) { Text("ยกเลิก") } })
}

@Composable
fun IconPicker(selected: String, onPick: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ICONS.forEach { ic -> FilterChip(selected == ic, { onPick(ic) }, { Text(ic) }) }
    }
}

@Composable
fun NumField(label: String, value: Float, modifier: Modifier = Modifier, onChange: (Float) -> Unit) {
    var t by remember(value) { mutableStateOf(if (value % 1f == 0f) value.toInt().toString() else value.toString()) }
    OutlinedTextField(t, { t = it; it.toFloatOrNull()?.let(onChange) }, modifier, label = { Text(label) }, singleLine = true)
}

@Composable
fun EditorDialog(m: MacroEntity, onDismiss: () -> Unit, onSave: (MacroEntity) -> Unit) {
    val ctx = LocalContext.current
    val acts = remember { mutableStateListOf<MacroAction>().also { it.addAll(m.actions()) } }
    var name by remember { mutableStateOf(m.name) }
    var game by remember { mutableStateOf(m.game) }
    var desc by remember { mutableStateOf(m.description) }
    var icon by remember { mutableStateOf(m.icon) }
    var loops by remember { mutableIntStateOf(m.loops) }
    var speed by remember { mutableFloatStateOf(m.speed) }
    fun addImage(type: String) {
        val c = MacroRuntime.pendingCrop.value
        if (c == null) toast(ctx, "ยังไม่มีภาพอ้างอิง: ไปแท็บ Smart แล้วกด Crop ก่อน")
        else acts.add(MacroAction(type, imageB64 = c.b64, timeoutMs = 5000, tapOnFound = type == ActionType.FIND_IMAGE))
    }
    AlertDialog(onDismissRequest = onDismiss, modifier = Modifier.fillMaxWidth(), title = { Text("Editor") }, text = {
        Column {
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("ชื่อ Macro") }, singleLine = true)
            OutlinedTextField(game, { game = it }, Modifier.fillMaxWidth(), label = { Text("เกม/แอป") }, singleLine = true)
            OutlinedTextField(desc, { desc = it }, Modifier.fillMaxWidth(), label = { Text("คำอธิบาย") })
            IconPicker(icon) { icon = it }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NumField("รอบ (0=ไม่จำกัด)", loops.toFloat(), Modifier.weight(1f)) { loops = it.toInt() }
                NumField("ความเร็ว", speed, Modifier.weight(1f)) { if (it > 0) speed = it }
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton({ acts.add(MacroAction(ActionType.WAIT, durationMs = 1000)) }) { Text("+Wait") }
                TextButton({ acts.add(MacroAction(ActionType.TAP, 500f, 1000f)) }) { Text("+Tap") }
                TextButton({ acts.add(MacroAction(ActionType.SWIPE, 500f, 1500f, 500f, 700f, 400)) }) { Text("+Swipe") }
                TextButton({ acts.add(MacroAction(ActionType.LONG_PRESS, 500f, 1000f, durationMs = 800)) }) { Text("+Long") }
                TextButton({ addImage(ActionType.FIND_IMAGE) }) { Text("+FindImg") }
                TextButton({ acts.add(MacroAction(ActionType.FIND_TEXT, text = "OK", timeoutMs = 5000, tapOnFound = true)) }) { Text("+FindText") }
                TextButton({ addImage(ActionType.IF_IMAGE) }) { Text("+IfImg") }
                TextButton({ acts.add(MacroAction(ActionType.IF_TEXT, text = "OK")) }) { Text("+IfText") }
                TextButton({ acts.add(MacroAction(ActionType.REPEAT, count = 3, gotoFound = 1)) }) { Text("+Repeat") }
                TextButton({ acts.add(MacroAction(ActionType.KEY, keyCode = 66)) }) { Text("+Key") }
                TextButton({ acts.add(MacroAction(ActionType.STOP)) }) { Text("+Stop") }
            }
            LazyColumn(Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(acts) { i, a ->
                    val isImg = a.type in ActionType.IMAGE; val isTxt = a.type in ActionType.TEXT
                    Card { Column(Modifier.padding(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}. ${a.type}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            TextButton({ if (i > 0) { val t = acts[i]; acts[i] = acts[i - 1]; acts[i - 1] = t } }) { Text("▲") }
                            TextButton({ if (i < acts.lastIndex) { val t = acts[i]; acts[i] = acts[i + 1]; acts[i + 1] = t } }) { Text("▼") }
                            TextButton({ acts.removeAt(i) }) { Text("✕") }
                        }
                        if (a.type in ActionType.TOUCH) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            NumField("x", a.x, Modifier.weight(1f)) { acts[i] = a.copy(x = it) }
                            NumField("y", a.y, Modifier.weight(1f)) { acts[i] = a.copy(y = it) }
                        }
                        if (a.type == ActionType.SWIPE) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            NumField("x2", a.x2, Modifier.weight(1f)) { acts[i] = a.copy(x2 = it) }
                            NumField("y2", a.y2, Modifier.weight(1f)) { acts[i] = a.copy(y2 = it) }
                        }
                        if (a.type == ActionType.KEY) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            NumField("keyCode (66=Enter,67=Del,4=Back,3=Home)", a.keyCode.toFloat(), Modifier.weight(1f)) { acts[i] = a.copy(keyCode = it.toInt()) }
                            OutlinedTextField(a.text, { acts[i] = a.copy(text = it.take(1)) }, Modifier.weight(1f), label = { Text("ตัวอักษร") }, singleLine = true)
                        }
                        if (isImg) b64ToImage(a.imageB64)?.let { Image(it, null, Modifier.heightIn(max = 64.dp)) }
                        if (isTxt) OutlinedTextField(a.text, { acts[i] = a.copy(text = it) }, Modifier.fillMaxWidth(), label = { Text("ข้อความที่ค้นหา (OCR)") }, singleLine = true)
                        if (isImg || isTxt) {
                            if (isImg) NumField("Confidence 0-1", a.threshold, Modifier.fillMaxWidth()) { acts[i] = a.copy(threshold = it.coerceIn(0f, 1f)) }
                            NumField("Timeout ms (0 = ตรวจครั้งเดียว)", a.timeoutMs.toFloat(), Modifier.fillMaxWidth()) { acts[i] = a.copy(timeoutMs = it.toLong()) }
                            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(a.tapOnFound, { acts[i] = a.copy(tapOnFound = it) }); Text("แตะเมื่อพบ") }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                NumField("พบ→ข้อ (-1ถัดไป,0หยุด)", a.gotoFound.toFloat(), Modifier.weight(1f)) { acts[i] = a.copy(gotoFound = it.toInt()) }
                                NumField("ไม่พบ→ข้อ", a.gotoMissing.toFloat(), Modifier.weight(1f)) { acts[i] = a.copy(gotoMissing = it.toInt()) }
                            }
                            Text("ROI (ค้นเฉพาะพื้นที่ px, กว้าง/สูง 0 = ทั้งจอ)", style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                NumField("x", a.roiX, Modifier.weight(1f)) { acts[i] = a.copy(roiX = it) }
                                NumField("y", a.roiY, Modifier.weight(1f)) { acts[i] = a.copy(roiY = it) }
                                NumField("w", a.roiW, Modifier.weight(1f)) { acts[i] = a.copy(roiW = it) }
                                NumField("h", a.roiH, Modifier.weight(1f)) { acts[i] = a.copy(roiH = it) }
                            }
                        }
                        if (a.type == ActionType.REPEAT) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            NumField("จำนวนครั้ง", a.count.toFloat(), Modifier.weight(1f)) { acts[i] = a.copy(count = it.toInt()) }
                            NumField("วนกลับไปข้อ", a.gotoFound.toFloat(), Modifier.weight(1f)) { acts[i] = a.copy(gotoFound = it.toInt()) }
                        }
                        if (a.type != ActionType.STOP) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (a.type in ActionType.TOUCH || a.type == ActionType.WAIT)
                                NumField("ระยะเวลา ms", a.durationMs.toFloat(), Modifier.weight(1f)) { acts[i] = a.copy(durationMs = it.toLong()) }
                            NumField("หน่วงก่อน ms", a.delayMs.toFloat(), Modifier.weight(1f)) { acts[i] = a.copy(delayMs = it.toLong()) }
                        }
                    } }
                }
            }
        }
    }, confirmButton = {
        TextButton({
            if (name.isBlank()) toast(ctx, "กรุณาใส่ชื่อ Macro")
            else onSave(m.copy(name = name.trim(), game = game.trim(), description = desc, icon = icon, loops = loops, speed = speed,
                actionsJson = MacroAction.listToJson(acts.toList()), actionCount = acts.size))
        }) { Text("Save") }
    }, dismissButton = { TextButton(onDismiss) { Text("ยกเลิก") } })
}
