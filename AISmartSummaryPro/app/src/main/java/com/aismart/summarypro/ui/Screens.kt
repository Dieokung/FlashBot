package com.aismart.summarypro.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aismart.summarypro.*
import com.aismart.summarypro.data.*

// ---------- helpers ----------
fun openListenerSettings(c: Context) = c.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
fun openOverlaySettings(c: Context) =
    c.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}")))
fun openAppNotifSettings(c: Context) =
    c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))
fun openAppInfo(c: Context) =
    c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}")))
fun openBatterySettings(c: Context) =
    c.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))

@Composable
fun WarnCard(text: String, button: String, onClick: () -> Unit) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.WarningAmber, null, tint = Warn)
            Spacer(Modifier.width(10.dp))
            Text(text, Modifier.weight(1f), fontSize = 13.sp)
        }
        Spacer(Modifier.height(10.dp))
        PButton(button, onClick, filled = false)
    }
}

@Composable
fun StatCard(label: String, value: Int, modifier: Modifier) {
    GlassCard(modifier) {
        Text(value.toString(), fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Muted, fontSize = 12.sp)
    }
}

@Composable
fun SummaryCard(item: SummaryEntity, onPin: (() -> Unit)?, onDelete: (() -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val tasks = remember(item.tasksJson) { parseTasks(item.tasksJson) }
    val replies = remember(item.repliesJson) { parseStrings(item.repliesJson) }
    GlassCard(Modifier.fillMaxWidth(), onClick = { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item.appLabel, color = Purple, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Spacer(Modifier.width(8.dp))
            Pill(importanceLabel(item.importance), importanceColor(item.importance))
            Spacer(Modifier.weight(1f))
            Text(fmtTime(item.createdAt), color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text(item.text, fontSize = 14.sp, maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
        Text("${item.messageCount} ข้อความ", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 10.dp)) {
                if (tasks.isNotEmpty()) {
                    Text("งาน/กำหนดการ", color = Muted, fontSize = 12.sp)
                    tasks.forEach {
                        val whenText = listOf(it.date, it.time).filter { s -> s.isNotBlank() && s != "null" }.joinToString(" ")
                        Text("• ${it.title}" + if (whenText.isNotBlank()) " — $whenText" else "", fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (item.translation.isNotBlank()) {
                    Text("คำแปล", color = Muted, fontSize = 12.sp)
                    Text(item.translation, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                }
                if (replies.isNotEmpty()) {
                    Text("คำตอบที่แนะนำ (แตะเพื่อคัดลอก)", color = Muted, fontSize = 12.sp)
                    replies.forEach { r ->
                        Box(
                            Modifier.padding(top = 4.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .background(SurfaceHi).clickable { clipboard.setText(AnnotatedString(r)) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) { Text(r, fontSize = 13.sp) }
                    }
                }
                if (onPin != null || onDelete != null) {
                    Row(Modifier.padding(top = 8.dp)) {
                        if (onPin != null) TextButton(onClick = onPin) {
                            Icon(if (item.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp)); Text(if (item.pinned) "เลิกปักหมุด" else "ปักหมุด")
                        }
                        if (onDelete != null) TextButton(onClick = onDelete) {
                            Icon(Icons.Outlined.Delete, null, Modifier.size(16.dp), tint = Danger)
                            Spacer(Modifier.width(6.dp)); Text("ลบ", color = Danger)
                        }
                    }
                }
            }
        }
    }
}

// ---------- 1. Home ----------
@Composable
fun HomeScreen(vm: MainViewModel, go: (String) -> Unit) {
    val c = LocalContext.current
    val s by vm.settings.collectAsState()
    val total by vm.total.collectAsState()
    val done by vm.done.collectAsState()
    val pending by vm.pending.collectAsState()
    val failed by vm.failed.collectAsState()
    val ai by vm.aiState.collectAsState()
    val connected by ServiceState.listenerConnected.collectAsState()
    val granted by vm.listenerGranted.collectAsState()
    val latest by vm.latest.collectAsState()
    val cur = s

    Page("AI Smart Summary", "ผู้ช่วยสรุปข้อความอัจฉริยะ") {
        if (cur == null) {
            item { Skeleton(Modifier.fillMaxWidth().height(32.dp)) }
            item { Skeleton(Modifier.fillMaxWidth().height(90.dp), androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) }
            item { Skeleton(Modifier.fillMaxWidth().height(90.dp), androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) }
            return@Page
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                when (ai) {
                    AiState.ONLINE -> Pill("AI Online", Ok)
                    AiState.CHECKING -> Pill("กำลังตรวจสอบ…", Muted)
                    AiState.BAD_TOKEN -> Pill("Token ไม่ถูกต้อง", Warn)
                    AiState.NOT_CONFIGURED -> Pill("ยังไม่ตั้งค่า AI", Warn)
                    AiState.OFFLINE -> Pill("AI Offline", Danger)
                }
                val running = cur.monitoring && connected && granted
                Pill(if (running) "Service ทำงาน" else "Service หยุด", if (running) Ok else Muted)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { vm.checkAi(); vm.refreshPermissions() }) { Icon(Icons.Outlined.Refresh, "รีเฟรช") }
                IconButton(onClick = { go("settings") }) { Icon(Icons.Outlined.Settings, "ตั้งค่า") }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                ToggleRow(
                    "ระบบอัตโนมัติ",
                    if (cur.monitoring) "กำลังติดตามแอปที่เลือก ${cur.allowedApps.size} แอป" else "ปิดอยู่ — ไม่อ่านการแจ้งเตือน",
                    cur.monitoring
                ) { on -> if (on && !granted) go("privacy") else vm.setMonitoring(on) }
            }
        }
        if (!granted) item { WarnCard("ยังไม่ได้ให้สิทธิ์อ่านการแจ้งเตือน", "ไปเปิดสิทธิ์") { openListenerSettings(c) } }
        if (cur.allowedApps.isEmpty()) item { WarnCard("ยังไม่ได้เลือกแอปที่จะติดตาม", "เลือกแอป") { go("notif") } }
        if (cur.backendUrl.isBlank()) item { WarnCard("ยังไม่ได้ตั้งค่า Backend ของ AI", "ตั้งค่า AI") { go("ai") } }
        else if (!cur.aiConsent) item { WarnCard("AI ยังปิดอยู่ ข้อความจะไม่ถูกส่งออกจากเครื่อง", "เปิดใช้งาน AI") { go("ai") } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("ได้รับ", total, Modifier.weight(1f))
                StatCard("สรุปแล้ว", done, Modifier.weight(1f))
                StatCard("รอประมวลผล", pending, Modifier.weight(1f))
            }
        }
        if (failed > 0) item { WarnCard("มี $failed ข้อความที่ประมวลผลไม่สำเร็จ", "ลองใหม่") { vm.retryFailed() } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PButton("สรุปทันที", { vm.processNow() }, Modifier.weight(1f), icon = Icons.Outlined.AutoAwesome, enabled = pending > 0 && cur.aiConsent)
                PButton("หยุดทันที", { vm.emergencyStop() }, Modifier.weight(1f), icon = Icons.Outlined.PowerSettingsNew, filled = false, danger = true)
            }
        }
        item { Text("สรุปล่าสุด", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)) }
        val l = latest
        if (l == null) item { Skeleton(Modifier.fillMaxWidth().height(100.dp), androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) }
        else if (l.isEmpty()) item { Text("ยังไม่มีสรุป — เมื่อมีข้อความใหม่จากแอปที่เลือก สรุปจะแสดงที่นี่", color = Muted, fontSize = 13.sp) }
        else items(l, key = { it.id }) { SummaryCard(it, null, null) }
    }
}

// ---------- 2. History ----------
@Composable
fun HistoryScreen(vm: MainViewModel) {
    val list by vm.summaries.collectAsState()
    Page("ประวัติการสรุป", "แตะการ์ดเพื่อดูรายละเอียด") {
        val l = list
        if (l == null) {
            items(3) { Skeleton(Modifier.fillMaxWidth().height(110.dp), androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) }
        } else if (l.isEmpty()) {
            item { Text("ยังไม่มีประวัติการสรุป", color = Muted) }
        } else {
            items(l, key = { it.id }) {
                SummaryCard(it, onPin = { vm.togglePin(it.id) }, onDelete = { vm.deleteSummary(it.id) })
            }
        }
    }
}

// ---------- 3. Notification Manager ----------
private val RECOMMENDED = setOf("jp.naver.line.android", "com.facebook.orca", "com.discord", "org.telegram.messenger", "com.whatsapp")

@Composable
fun NotifScreen(vm: MainViewModel) {
    val c = LocalContext.current
    val s by vm.settings.collectAsState()
    val apps by vm.apps.collectAsState()
    val granted by vm.listenerGranted.collectAsState()
    val queue by vm.queue.collectAsState()
    val failed by vm.failed.collectAsState()
    LaunchedEffect(Unit) { vm.ensureApps() }
    var tab by remember { mutableIntStateOf(0) }
    var q by remember { mutableStateOf("") }

    Page("จัดการการแจ้งเตือน", "เลือกแอปที่อนุญาตให้อ่าน") {
        item {
            TabRow(selectedTabIndex = tab, containerColor = Color.Transparent, contentColor = Purple) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("แอปที่ติดตาม") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("คิวข้อความ") })
            }
        }
        if (!granted) item { WarnCard("ยังไม่ได้ให้สิทธิ์อ่านการแจ้งเตือน", "ไปเปิดสิทธิ์") { openListenerSettings(c) } }
        if (tab == 0) {
            item {
                OutlinedTextField(
                    q, { q = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("ค้นหาแอป") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
                )
            }
            val cur = s
            val list = apps
            if (cur == null || list == null) {
                items(5) { Skeleton(Modifier.fillMaxWidth().height(56.dp)) }
            } else {
                val shown = list.filter { q.isBlank() || it.label.contains(q, true) || it.pkg.contains(q, true) }
                    .sortedWith(compareByDescending<AppInfo> { it.pkg in cur.allowedApps }.thenByDescending { it.pkg in RECOMMENDED })
                items(shown, key = { it.pkg }) { a ->
                    Row(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                        .clickable { vm.toggleApp(a.pkg) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(38.dp).clip(CircleShape).background(SurfaceHi), contentAlignment = Alignment.Center) {
                            Text(a.label.take(1).uppercase(), color = Purple, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (a.pkg in RECOMMENDED) "แนะนำ • ${a.pkg}" else a.pkg, color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Switch(
                            checked = a.pkg in cur.allowedApps, onCheckedChange = { vm.toggleApp(a.pkg) },
                            colors = SwitchDefaults.colors(checkedTrackColor = Purple, checkedThumbColor = Color.White)
                        )
                    }
                }
            }
        } else {
            if (failed > 0) item { PButton("ลองประมวลผลที่ล้มเหลวใหม่ ($failed)", { vm.retryFailed() }, icon = Icons.Outlined.Refresh) }
            if (queue.isEmpty()) item { Text("ยังไม่มีข้อความในคิว", color = Muted) }
            items(queue, key = { it.id }) { m ->
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(m.appLabel, color = Purple, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        when (m.status) {
                            Status.WAITING -> Pill("Waiting", Warn)
                            Status.PROCESSING -> Pill("Processing", Blue)
                            Status.COMPLETED -> Pill("Completed", Ok)
                            else -> Pill("Failed", Danger)
                        }
                    }
                    Text(m.sender, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    Text(m.text, color = Muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ---------- 4. AI Configuration ----------
@Composable
fun AiConfigScreen(vm: MainViewModel) {
    val s by vm.settings.collectAsState()
    val ai by vm.aiState.collectAsState()
    val cur = s
    var showConsent by remember { mutableStateOf(false) }
    Page("ตั้งค่า AI", "เชื่อมต่อ Backend ที่เก็บ API Key ไว้อย่างปลอดภัย") {
        if (cur == null) { items(3) { Skeleton(Modifier.fillMaxWidth().height(90.dp), androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) }; return@Page }
        item {
            var url by remember(cur.backendUrl) { mutableStateOf(cur.backendUrl) }
            var token by remember(cur.token) { mutableStateOf(cur.token) }
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Backend", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("URL (https://…)") },
                    keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri))
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(token, { token = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("App Token") },
                    visualTransformation = PasswordVisualTransformation())
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    PButton("บันทึกและทดสอบ", { vm.saveBackend(url.trim(), token.trim()) }, icon = Icons.Outlined.Bolt)
                    when (ai) {
                        AiState.ONLINE -> Pill("เชื่อมต่อได้", Ok)
                        AiState.CHECKING -> Pill("กำลังตรวจ…", Muted)
                        AiState.BAD_TOKEN -> Pill("Token ผิด", Warn)
                        AiState.NOT_CONFIGURED -> Pill("ยังไม่ตั้งค่า", Warn)
                        AiState.OFFLINE -> Pill("เชื่อมต่อไม่ได้", Danger)
                    }
                }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                ToggleRow("ส่งข้อความไปสรุปด้วย AI", "ปิดอยู่จนกว่าคุณจะเปิดเอง", cur.aiConsent) { on ->
                    if (on) showConsent = true else vm.setConsent(false)
                }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                ToggleRow("แนะนำคำตอบกลับ", null, cur.replies) { vm.put(K.replies, it) }
                Spacer(Modifier.height(12.dp))
                Text("แปลสรุปเป็นภาษา", fontWeight = FontWeight.Medium)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("" to "ไม่แปล", "English" to "English", "Thai" to "ไทย", "Chinese" to "中文", "Japanese" to "日本語").forEach { (v, l) ->
                        FilterChip(selected = cur.translateTo == v, onClick = { vm.put(K.translateTo, v) }, label = { Text(l) })
                    }
                }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                SliderRow("ขนาด Batch ต่อครั้ง", cur.batchSize, 10..50, "ข้อความ") { vm.put(K.batch, it) }
                SliderRow("รอรวมข้อความก่อนส่ง", cur.delaySec, 10..120, "วินาที") { vm.put(K.delay, it) }
                Text("ยิ่งรอนาน ยิ่งรวมได้มาก ประหยัดการเรียก API", color = Muted, fontSize = 12.sp)
            }
        }
    }
    if (showConsent) {
        AlertDialog(
            onDismissRequest = { showConsent = false },
            title = { Text("ยืนยันการส่งข้อความไป AI") },
            text = { Text("ข้อความแจ้งเตือนจากแอปที่คุณเลือก (ชื่อผู้ส่ง เนื้อหา เวลา) จะถูกส่งไปยัง Backend ของคุณ เพื่อส่งต่อให้บริการ AI สรุป คุณปิดได้ทุกเมื่อ และกด \"หยุดทันที\" ได้ที่หน้าแรก") },
            confirmButton = { TextButton({ vm.setConsent(true); showConsent = false }) { Text("ยอมรับและเปิดใช้") } },
            dismissButton = { TextButton({ showConsent = false }) { Text("ยกเลิก") } }
        )
    }
}

// ---------- 5. Popup Customization ----------
@Composable
fun PopupCustomScreen(vm: MainViewModel, back: () -> Unit) {
    val c = LocalContext.current
    val s by vm.settings.collectAsState()
    val overlay by vm.overlayGranted.collectAsState()
    val cur = s
    Page("ปรับแต่ง Popup", "ลากส่วนหัวของ Popup เพื่อย้ายตำแหน่ง", onBack = back) {
        if (cur == null) { items(3) { Skeleton(Modifier.fillMaxWidth().height(80.dp), androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) }; return@Page }
        if (!overlay) item { WarnCard("ยังไม่ได้อนุญาต \"แสดงทับแอปอื่น\" ตอนนี้ระบบจะส่งเป็นการแจ้งเตือนสรุปแทน", "ไปเปิดสิทธิ์") { openOverlaySettings(c) } }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                ToggleRow("แสดง Popup เมื่อเปิดหน้าจอ", "แสดงหลังปลดล็อกเครื่อง", cur.popupEnabled) { vm.put(K.popupEnabled, it) }
                Spacer(Modifier.height(12.dp))
                ToggleRow("แสดงเฉพาะข้อความสำคัญ", null, cur.onlyImportant) { vm.put(K.onlyImportant, it) }
                Spacer(Modifier.height(12.dp))
                ToggleRow("แสดงสรุปบนหน้าล็อก", "ปิดไว้เพื่อความเป็นส่วนตัว — เปิดแล้วเนื้อหาอาจมองเห็นก่อนปลดล็อก", cur.showOnLock) { vm.put(K.showOnLock, it) }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("ขนาด Popup", fontWeight = FontWeight.Medium)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("เล็ก", "กลาง", "ใหญ่").forEachIndexed { i, l ->
                        FilterChip(selected = cur.popupSize == i, onClick = { vm.put(K.popupSize, i) }, label = { Text(l) })
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PButton("ทดลองแสดง", { vm.previewPopup() }, icon = Icons.Outlined.Visibility, enabled = overlay)
                    PButton("รีเซ็ตตำแหน่ง", { vm.resetPopupPosition() }, filled = false)
                }
            }
        }
    }
}

// ---------- 6. General Settings ----------
@Composable
fun GeneralSettingsScreen(vm: MainViewModel, back: () -> Unit) {
    val c = LocalContext.current
    val s by vm.settings.collectAsState()
    val cur = s
    Page("ตั้งค่าทั่วไป", onBack = back) {
        if (cur == null) { items(2) { Skeleton(Modifier.fillMaxWidth().height(80.dp), androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) }; return@Page }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                SliderRow("เก็บข้อความดิบที่สรุปแล้วไว้", cur.retentionHours, 1..72, "ชั่วโมง") { vm.put(K.retention, it) }
                Text("หลังครบกำหนด ข้อความดิบจะถูกลบ เหลือเฉพาะสรุป", color = Muted, fontSize = 12.sp)
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("ให้ทำงานต่อเนื่องในเบื้องหลัง", fontWeight = FontWeight.Medium)
                Text("บางยี่ห้อ (Xiaomi, OPPO, Vivo, Samsung) อาจปิดแอปเบื้องหลัง ให้ตั้งค่าแบตเตอรี่เป็น \"ไม่จำกัด\"", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PButton("ตั้งค่าแบตเตอรี่", { openBatterySettings(c) }, filled = false)
                    PButton("ข้อมูลแอป", { openAppInfo(c) }, filled = false)
                }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("AI Smart Summary Pro", fontWeight = FontWeight.SemiBold)
                Text("เวอร์ชัน 1.0.0", color = Muted, fontSize = 12.sp)
            }
        }
    }
}

// ---------- 7. Privacy & Permissions ----------
@Composable
fun PrivacyScreen(vm: MainViewModel, back: () -> Unit) {
    val c = LocalContext.current
    val s by vm.settings.collectAsState()
    val apps by vm.apps.collectAsState()
    val listener by vm.listenerGranted.collectAsState()
    val overlay by vm.overlayGranted.collectAsState()
    val notif by vm.notifGranted.collectAsState()
    LaunchedEffect(Unit) { vm.ensureApps() }
    var confirmDelete by remember { mutableStateOf(false) }
    val cur = s

    @Composable
    fun permRow(title: String, desc: String, ok: Boolean, action: () -> Unit) {
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Medium)
                    Text(desc, color = Muted, fontSize = 12.sp)
                }
                Spacer(Modifier.width(8.dp))
                if (ok) Pill("อนุญาตแล้ว", Ok) else PButton("เปิดสิทธิ์", action, filled = false)
            }
        }
    }

    Page("ความเป็นส่วนตัวและสิทธิ์", onBack = back) {
        item { permRow("อ่านการแจ้งเตือน", "จำเป็น — ใช้อ่านข้อความจากแอปที่คุณเลือกเท่านั้น", listener) { openListenerSettings(c) } }
        item { permRow("แสดงทับแอปอื่น", "ใช้แสดง Popup สรุป (ไม่บังคับ)", overlay) { openOverlaySettings(c) } }
        item { permRow("ส่งการแจ้งเตือน", "ใช้ส่งสรุปแทน Popup (ไม่บังคับ)", notif) { openAppNotifSettings(c) } }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("แอปที่กำลังถูกอ่าน", fontWeight = FontWeight.SemiBold)
                val names = cur?.allowedApps?.map { p -> apps?.firstOrNull { it.pkg == p }?.label ?: p }.orEmpty()
                Text(if (names.isEmpty()) "ไม่มี" else names.joinToString(", "), color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(10.dp))
                Text("ข้อมูลที่ส่งไป AI: ชื่อผู้ส่ง เนื้อหา และเวลาของข้อความ (เมื่อคุณเปิดใช้งาน AI เท่านั้น) แอปข้ามข้อความที่เหมือน OTP/รหัสยืนยัน และไม่อ่านแอปรหัสผ่าน API Key ไม่ได้อยู่ในแอป", color = Muted, fontSize = 12.sp)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PButton("หยุดทันที (ปิดอ่าน + ปิดส่ง AI)", { vm.emergencyStop() }, Modifier.fillMaxWidth(), icon = Icons.Outlined.PowerSettingsNew, danger = true)
                PButton("ลบประวัติทั้งหมด", { confirmDelete = true }, Modifier.fillMaxWidth(), icon = Icons.Outlined.DeleteForever, filled = false, danger = true)
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("ลบประวัติทั้งหมด?") },
            text = { Text("ข้อความในคิวและสรุปทั้งหมดจะถูกลบถาวร") },
            confirmButton = { TextButton({ vm.clearAll(); confirmDelete = false }) { Text("ลบ", color = Danger) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("ยกเลิก") } }
        )
    }
}

// ---------- More hub ----------
@Composable
fun MoreScreen(go: (String) -> Unit) {
    Page("เพิ่มเติม") {
        item { hub("ปรับแต่ง Popup", "ขนาด ตำแหน่ง ตัวกรอง", Icons.Outlined.PictureInPicture) { go("popup") } }
        item { hub("ตั้งค่าทั่วไป", "การเก็บข้อมูล แบตเตอรี่", Icons.Outlined.Tune) { go("settings") } }
        item { hub("ความเป็นส่วนตัวและสิทธิ์", "สิทธิ์ ลบประวัติ หยุดทันที", Icons.Outlined.Shield) { go("privacy") } }
    }
}

@Composable
private fun hub(title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Purple.copy(.35f), Blue.copy(.35f)))), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = TextMain)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(sub, color = Muted, fontSize = 12.sp)
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = Muted)
        }
    }
}
