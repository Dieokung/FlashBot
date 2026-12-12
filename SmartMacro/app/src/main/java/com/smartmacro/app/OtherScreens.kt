package com.smartmacro.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartmacro.app.data.*
import com.smartmacro.app.engine.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun RecorderScreen(vm: MacroViewModel, onSaved: () -> Unit) {
    val ctx = LocalContext.current
    val recording by MacroRuntime.recording.collectAsStateWithLifecycle()
    val rec by MacroRuntime.recorded.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }; var game by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }; var icon by remember { mutableStateOf("🎮") }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Macro Recorder", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("ชื่อ Macro") }, singleLine = true)
        OutlinedTextField(game, { game = it }, Modifier.fillMaxWidth(), label = { Text("ชื่อเกม/แอป") }, singleLine = true)
        OutlinedTextField(desc, { desc = it }, Modifier.fillMaxWidth(), label = { Text("คำอธิบาย") })
        IconPicker(icon) { icon = it }
        Button(enabled = !recording, onClick = {
            val s = MacroAccessibilityService.instance
            if (s == null) toast(ctx, "ต้องเปิด Accessibility ก่อน (Settings)") else { s.startRecording(); (ctx as? Activity)?.moveTaskToBack(true) }
        }) { Text(if (recording) "กำลังบันทึก..." else "⏺ เริ่มบันทึก (ไปที่แอปเป้าหมาย แล้วกด ⏹ มุมขวาบนเมื่อเสร็จ)") }
        Text("บันทึกแล้ว ${rec.size} actions (Tap/Long Press/Swipe และคีย์บอร์ดภายนอกถ้ามี)")
        Button(enabled = rec.isNotEmpty() && name.isNotBlank() && !recording, onClick = {
            vm.save(name.trim(), game.trim(), desc, icon, rec); MacroRuntime.recorded.value = emptyList(); name = ""; game = ""; desc = ""; onSaved()
        }) { Text("💾 บันทึกลง Library") }
        OutlinedButton(enabled = name.isNotBlank() && !recording, onClick = { vm.save(name.trim(), game.trim(), desc, icon, emptyList()); onSaved() }) { Text("สร้าง Macro ว่างเพื่อไปประกอบใน Editor") }
    }
}

@Composable
fun SmartScreen(onGoLibrary: () -> Unit) {
    val ctx = LocalContext.current
    val crop by MacroRuntime.pendingCrop.collectAsStateWithLifecycle()
    val test by MacroRuntime.lastTest.collectAsStateWithLifecycle()
    var capturing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { capturing = ScreenCaptureService.instance != null; delay(1000) } }
    val projLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val d = r.data
        if (r.resultCode == Activity.RESULT_OK && d != null) ScreenCaptureService.start(ctx, r.resultCode, d) else toast(ctx, "ไม่ได้รับอนุญาตจับภาพหน้าจอ")
    }
    fun requestCapture() = projLauncher.launch(ctx.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { requestCapture() }
    fun needA11y(): MacroAccessibilityService? = MacroAccessibilityService.instance.also { if (it == null) toast(ctx, "ต้องเปิด Accessibility ก่อน") }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Smart Macro", style = MaterialTheme.typography.titleLarge)
        Text(if (capturing) "✅ การจับภาพหน้าจอ: เปิดอยู่" else "❌ การจับภาพหน้าจอ: ยังไม่เปิด")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !capturing, onClick = {
                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else requestCapture()
            }) { Text("เปิดการจับภาพ") }
            OutlinedButton(enabled = capturing, onClick = { ScreenCaptureService.stop(ctx) }) { Text("ปิด") }
        }
        if (Build.VERSION.SDK_INT >= 34) Text("Android 14+: ระบบจะถามสิทธิ์จับภาพทุกครั้งที่เปิดใหม่", style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text("1) ไปหน้าที่ต้องการ แล้วกด Crop (มีเวลา 3 วินาที) จากนั้นลากเลือกพื้นที่ปุ่ม/ไอคอน", style = MaterialTheme.typography.bodySmall)
        Button(enabled = capturing, onClick = { needA11y()?.let { it.startCrop(); (ctx as? Activity)?.moveTaskToBack(true) } }) { Text("✂ Crop ภาพอ้างอิง") }
        crop?.let { c -> b64ToImage(c.b64)?.let { Image(it, null, Modifier.heightIn(max = 100.dp)) }; Text("ภาพอ้างอิง ${c.w}x${c.h} ที่ (${c.x},${c.y}) — ใช้ใน Editor ผ่านปุ่ม +FindImg / +IfImg", style = MaterialTheme.typography.bodySmall) }
        Text("2) ทดสอบก่อนใช้จริง (มีเวลา 3 วินาทีให้สลับหน้า)", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = capturing && crop != null, onClick = { needA11y()?.let { it.testFindImage(); (ctx as? Activity)?.moveTaskToBack(true) } }) { Text("ทดสอบหาภาพ") }
            OutlinedButton(enabled = capturing, onClick = { needA11y()?.let { it.testOcr(); (ctx as? Activity)?.moveTaskToBack(true) } }) { Text("ทดสอบ OCR") }
        }
        if (test.isNotBlank()) Text(test, style = MaterialTheme.typography.bodySmall)
        Text("3) ไปที่ Library > Edit (หรือแท็บ Editor) แล้วเพิ่ม FindImg/FindText/If/Repeat/Stop ตั้ง Confidence, Timeout, ROI และจุดกระโดดตามเงื่อนไข", style = MaterialTheme.typography.bodySmall)
        Text("OCR รองรับอักษรละติน/ตัวเลข (ML Kit ยังไม่รองรับภาษาไทย) — สำหรับข้อความไทยให้ใช้ Find Image", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = onGoLibrary) { Text("ไปที่ Library") }
    }
}

fun launchApp(ctx: Context, pkg: String): Boolean {
    val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
    return if (i == null) { toast(ctx, "ไม่พบแอป $pkg ในเครื่อง"); false } else { ctx.startActivity(i); true }
}

@Composable
fun AppPickerDialog(onDismiss: () -> Unit, onPick: (label: String, pkg: String) -> Unit) {
    val ctx = LocalContext.current
    val apps = remember {
        val pm = ctx.packageManager
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }.distinctBy { it.second }.sortedBy { it.first.lowercase() }
    }
    var q by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("เลือกแอป/เกม") }, text = {
        Column {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), label = { Text("ค้นหา") }, singleLine = true)
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(apps.filter { q.isBlank() || it.first.contains(q, true) || it.second.contains(q, true) }, key = { it.second }) { (l, p) ->
                    TextButton({ onPick(l, p) }, Modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth()) { Text(l); Text(p, style = MaterialTheme.typography.bodySmall) } }
                }
            }
        }
    }, confirmButton = {}, dismissButton = { TextButton(onDismiss) { Text("ปิด") } })
}

@Composable
fun GameProfileDialog(g: GameProfileEntity, onDismiss: () -> Unit, onSave: (GameProfileEntity) -> Unit) {
    val isNew = g.name.isBlank()
    var name by remember { mutableStateOf(g.name) }; var pkg by remember { mutableStateOf(g.packageName) }; var notes by remember { mutableStateOf(g.notes) }
    var picking by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Game Profile") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("ชื่อเกม/แอป (ต้องตรงกับช่อง 'เกม/แอป' ของ Macro)") }, enabled = isNew, singleLine = true)
            OutlinedTextField(pkg, { pkg = it }, Modifier.fillMaxWidth(), label = { Text("Package name") }, singleLine = true)
            OutlinedButton({ picking = true }) { Text("เลือกจากแอปที่ติดตั้ง") }
            OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth(), label = { Text("บันทึก") })
        }
    }, confirmButton = { TextButton({ if (name.isNotBlank()) onSave(GameProfileEntity(name.trim(), pkg.trim(), notes)) }) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("ยกเลิก") } })
    if (picking) AppPickerDialog({ picking = false }) { l, p -> pkg = p; if (name.isBlank()) name = l; picking = false }
}

@Composable
fun GamesScreen(vm: MacroViewModel) {
    val ctx = LocalContext.current
    val macros by vm.macros.collectAsStateWithLifecycle()
    val profiles by vm.games.collectAsStateWithLifecycle()
    val names = (profiles.map { it.name } + macros.map { it.game }).filter { it.isNotBlank() }.distinct().sorted()
    var editing by remember { mutableStateOf<GameProfileEntity?>(null) }
    var expanded by remember { mutableStateOf<String?>(null) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Game Profiles", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Button({ editing = GameProfileEntity("", "", "") }) { Text("+ Profile") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(names, key = { it }) { n ->
                val prof = profiles.find { it.name == n }; val ms = macros.filter { it.game == n }
                val pkg = prof?.packageName ?: ""
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                    Text("🎮 $n • ${ms.size} macro", style = MaterialTheme.typography.titleMedium)
                    if (pkg.isNotBlank()) Text(pkg, style = MaterialTheme.typography.bodySmall)
                    if (!prof?.notes.isNullOrBlank()) Text(prof!!.notes, style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        if (pkg.isNotBlank()) TextButton({ launchApp(ctx, pkg) }) { Text("เปิดเกม") }
                        TextButton({ editing = prof ?: GameProfileEntity(n, "", "") }) { Text("Edit profile") }
                        TextButton({ expanded = if (expanded == n) null else n }) { Text(if (expanded == n) "ซ่อน Macro" else "ดู Macro") }
                        if (prof != null) TextButton({ vm.deleteGame(prof) }) { Text("ลบ profile", color = Color(0xFFFF6B6B)) }
                    }
                    if (expanded == n) ms.forEach { m ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${m.icon} ${m.name}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            TextButton({ playMacro(ctx, vm, m) }) { Text("▶") }
                            if (pkg.isNotBlank()) TextButton({ if (launchApp(ctx, pkg)) playMacro(ctx, vm, m, 6000) }) { Text("เปิดเกม+▶") }
                        }
                    }
                } }
            }
        }
    }
    editing?.let { g -> GameProfileDialog(g, { editing = null }) { vm.saveGame(it); editing = null } }
}

@Composable
fun HistoryScreen(vm: MacroViewModel) {
    val ctx = LocalContext.current
    val log by MacroRuntime.log.collectAsStateWithLifecycle()
    val ps by MacroRuntime.playState.collectAsStateWithLifecycle()
    val runs by vm.runs.collectAsStateWithLifecycle()
    val df = remember { SimpleDateFormat("d MMM HH:mm:ss", Locale("th")) }
    Column {
        Text("Execution History", style = MaterialTheme.typography.titleLarge)
        if (ps.running) {
            Text("▶ ${ps.name}: action ${ps.index}/${ps.total}, รอบ ${ps.loop}/${if (ps.loops <= 0) "∞" else ps.loops}${if (ps.paused) " (หยุดชั่วคราว)" else ""}")
            LinearProgressIndicator(progress = { if (ps.total == 0) 0f else ps.index / ps.total.toFloat() }, Modifier.fillMaxWidth())
            Row {
                TextButton({ MacroAccessibilityService.instance?.let { if (ps.paused) it.resumePlayback() else it.pausePlayback() } }) { Text(if (ps.paused) "Resume" else "Pause") }
                TextButton({ MacroAccessibilityService.instance?.stopPlayback() }) { Text("⏹ Stop", color = Color(0xFFFF6B6B)) }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            TextButton({ vm.clearRuns() }) { Text("ล้างประวัติ") }
            TextButton({ ctx.share(Logger.readTail()) }) { Text("ส่งออกไฟล์ Log") }
            TextButton({ Logger.clear(); MacroRuntime.log.value = emptyList() }) { Text("ล้าง Log") }
        }
        LazyColumn(Modifier.weight(1f)) {
            item { Text("ประวัติการเล่น", style = MaterialTheme.typography.titleMedium) }
            items(runs, key = { it.id }) { r -> Text("${df.format(Date(r.startedAt))} • ${r.macroName} • ${r.status} • ${r.durationMs / 1000}s", style = MaterialTheme.typography.bodySmall) }
            item { Spacer(Modifier.height(8.dp)); Text("Log สด", style = MaterialTheme.typography.titleMedium) }
            items(log.reversed()) { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
fun SettingsScreen(vm: MacroViewModel) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var a11y by remember { mutableStateOf(false) }; var cap by remember { mutableStateOf(false) }
    var batt by remember { mutableStateOf(false) }; var notif by remember { mutableStateOf(true) }
    var pastingRestore by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<String?>(null) }; var testing by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf(Prefs.blockedText(ctx)) }
    var picking by remember { mutableStateOf(false) }
    var pendingBackup by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            a11y = MacroAccessibilityService.instance != null; cap = ScreenCaptureService.instance != null
            batt = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
            notif = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            delay(1000)
        }
    }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) toast(ctx, if (writeText(ctx, uri, pendingBackup)) "Backup แล้ว" else "Backup ไม่สำเร็จ")
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { val t = readText(ctx, uri); if (t == null) toast(ctx, "อ่านไฟล์ไม่สำเร็จ") else vm.restoreJson(t) { toast(ctx, it) } }
    }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Settings & Permissions", style = MaterialTheme.typography.titleLarge)
        Text(if (a11y) "✅ Accessibility Service: เปิดอยู่ (จำเป็นสำหรับบันทึก/เล่น)" else "❌ Accessibility Service: ยังไม่เปิด (จำเป็น)")
        Button({ ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("เปิดหน้าตั้งค่า Accessibility") }
        Text(if (cap) "✅ Screen Capture: เปิดอยู่" else "⚪ Screen Capture: ปิด (ต้องใช้เฉพาะ Smart — เปิดที่แท็บ Smart)")
        Text(if (notif) "✅ การแจ้งเตือน: อนุญาต" else "⚠ การแจ้งเตือน: ยังไม่อนุญาต (จะขอตอนเปิดการจับภาพ)")
        Text(if (batt) "✅ Battery Optimization: ยกเว้นแล้ว (เล่นต่อเนื่องได้ดี)" else "⚠ Battery Optimization: ยังเปิดอยู่ อาจถูกระบบปิดบริการเมื่อเล่นนาน")
        if (!batt) Button({
            try { ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))) }
            catch (e: Exception) { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }) { Text("ยกเว้น Battery Optimization") }
        HorizontalDivider()
        Text("ความเข้ากันได้ (Android API ${Build.VERSION.SDK_INT})", style = MaterialTheme.typography.titleMedium)
        Text(listOf(
            if (Build.VERSION.SDK_INT >= 29) "✅ รุ่น Android รองรับ (10+)" else "❌ ต้องใช้ Android 10 ขึ้นไป",
            "✅ จำลอง Tap/Swipe/Long Press (Accessibility gesture)",
            "✅ จับภาพหน้าจอด้วย MediaProjection" + if (Build.VERSION.SDK_INT >= 34) " (ขอสิทธิ์ทุกครั้งใน Android 14+)" else "",
            "⚠ แอป/เกมที่ตั้ง FLAG_SECURE จะจับภาพไม่ได้ (ภาพเป็นสีดำ) — แอปจะแจ้งเตือนใน Log",
            "⚠ คีย์บอร์ดภายนอก: บันทึกได้ แต่เล่นซ้ำได้เฉพาะ Back/Home/Recents และพิมพ์ลงช่องกรอกที่โฟกัสอยู่",
            "⚠ OCR อ่านอักษรละติน/ตัวเลขเท่านั้น (ไม่รองรับไทย)",
            "⚠ แอปธนาคาร/ระบบรักษาความปลอดภัยอาจบล็อก Accessibility — แอปนี้ไม่หลบเลี่ยง"
        ).joinToString("\n"), style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text("รายชื่อแอปที่ห้ามควบคุม (package คั่นด้วย ,)", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(blocked, { blocked = it }, Modifier.fillMaxWidth(), label = { Text("เช่น com.bank.app,com.game.x") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ Prefs.setBlocked(ctx, blocked); toast(ctx, "บันทึกแล้ว") }) { Text("บันทึก") }
            OutlinedButton({ picking = true }) { Text("เพิ่มจากแอปที่ติดตั้ง") }
        }
        HorizontalDivider()
        Text("Backup / Restore", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ scope.launch { try { pendingBackup = vm.backupJson(); backupLauncher.launch("smartmacro-backup.json") } catch (e: Exception) { Logger.e("backup", e); toast(ctx, "Backup ไม่สำเร็จ: ${e.message}") } } }) { Text("Backup ไฟล์") }
            OutlinedButton({ restoreLauncher.launch(arrayOf("*/*")) }) { Text("Restore ไฟล์") }
            OutlinedButton({ pastingRestore = true }) { Text("วาง JSON") }
        }
        HorizontalDivider()
        Button(enabled = !testing, onClick = { scope.launch { testing = true; report = try { vm.selfTest() } catch (e: Exception) { Logger.e("selftest", e); "ทดสอบล้มเหลว: ${e.message}" }; testing = false } }) { Text(if (testing) "กำลังทดสอบ..." else "🧪 ทดสอบระบบ (Self-test)") }
    }
    report?.let { AlertDialog(onDismissRequest = { report = null }, title = { Text("ผลการทดสอบ") }, text = { Text(it) }, confirmButton = { TextButton({ report = null }) { Text("ปิด") } }) }
    if (pastingRestore) TextInputDialog("วาง JSON Backup/Macro", "", { pastingRestore = false }) { vm.restoreJson(it) { r -> toast(ctx, r) }; pastingRestore = false }
    if (picking) AppPickerDialog({ picking = false }) { _, p -> blocked = if (blocked.isBlank()) p else "$blocked,$p"; picking = false }
}
