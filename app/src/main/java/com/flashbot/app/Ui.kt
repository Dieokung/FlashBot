package com.flashbot.app

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val Orange = Color(0xFFFF5722)
private val Green = Color(0xFF3DDC84)
private val Grey = Color(0xFF8A8A90)

@Composable
fun FlashBotTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Orange, onPrimary = Color.White,
            background = Color(0xFF0B0B0C), onBackground = Color(0xFFEDEDED),
            surface = Color(0xFF17171A), onSurface = Color(0xFFEDEDED),
            surfaceVariant = Color(0xFF232327), error = Color(0xFFFF6B6B)
        ),
        content = content
    )
}

private fun statusOf(p: Product, now: Long): Pair<String, Color> {
    val rem = p.startTimeMillis - now
    return when {
        p.launched -> "เปิดหน้าสินค้าแล้ว" to Green
        !p.armed -> (if (rem <= 0) "เลยเวลาแล้ว" else "หยุดอยู่") to Grey
        rem <= 0 -> "ถึงเวลาแล้ว" to Orange
        rem <= WARN_BEFORE_MS -> "ใกล้เริ่ม!" to Orange
        else -> "กำลังรอ" to Green
    }
}

@Composable
fun FlashBotApp(vm: MainViewModel = viewModel()) {
    val ctx = LocalContext.current
    val products by vm.products.collectAsState()
    val latest by rememberUpdatedState(products)
    var now by remember { mutableLongStateOf(Clock.now()) }
    var editing by remember { mutableStateOf<Product?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    // Per-frame countdown + foreground auto-launch at the exact start time.
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { }
            now = Clock.now()
            latest.filter {
                it.armed && !it.launched &&
                    now >= it.startTimeMillis && now - it.startTimeMillis < 60_000
            }.forEach { vm.fireForeground(it) }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editing = null; showDialog = true },
                containerColor = Orange, contentColor = Color.White
            ) { Icon(Icons.Default.Add, contentDescription = "เพิ่มสินค้า") }
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("FlashBot", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Orange)
                Text("ผู้ช่วยเตรียมพร้อม Flash Sale", color = Grey, fontSize = 13.sp)
                AutoBuyCard()
            }
            if (products.isEmpty()) {
                item {
                    Text(
                        "ยังไม่มีสินค้า กดปุ่ม + เพื่อเพิ่ม",
                        color = Grey, modifier = Modifier.padding(top = 48.dp)
                    )
                }
            }
            items(products, key = { it.id }) { p ->
                ProductCard(
                    p, now,
                    onStart = { vm.start(p)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() } },
                    onStop = { vm.stop(p) },
                    onOpen = {
                        if (!vm.openNow(p)) Toast.makeText(ctx, "เปิดลิงก์ไม่ได้", Toast.LENGTH_LONG).show()
                    },
                    onEdit = { editing = p; showDialog = true },
                    onDelete = { vm.delete(p) }
                )
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showDialog) {
        ProductDialog(
            initial = editing,
            onDismiss = { showDialog = false },
            onSave = { vm.save(it); showDialog = false }
        )
    }
}

@Composable
private fun ProductCard(
    p: Product, now: Long,
    onStart: () -> Unit, onStop: () -> Unit, onOpen: () -> Unit,
    onEdit: () -> Unit, onDelete: () -> Unit
) {
    val rem = (p.startTimeMillis - now).coerceAtLeast(0)
    val (status, statusColor) = statusOf(p, now)
    val urlOk = ProductLauncher.isValidUrl(p.url)
    val df = remember { SimpleDateFormat("d MMM yyyy HH:mm:ss", Locale.getDefault()) }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    p.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
                    modifier = Modifier.weight(1f), maxLines = 2
                )
                Text(
                    status, color = statusColor, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(statusColor.copy(alpha = 0.15f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            val d = rem / 86_400_000
            val h = (rem / 3_600_000) % 24
            val m = (rem / 60_000) % 60
            val s = (rem / 1000) % 60
            val ms = rem % 1000
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "%02d:%02d:%02d:%02d".format(d, h, m, s),
                    fontSize = 38.sp, fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace, color = Orange
                )
                Text(
                    ".%03d".format(ms), fontSize = 22.sp, fontFamily = FontFamily.Monospace,
                    color = Orange.copy(alpha = 0.7f), modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            Text("วัน : ชม. : นาที : วินาที . มิลลิวินาที", color = Grey, fontSize = 11.sp)

            Text("เริ่มขาย ${df.format(Date(p.startTimeMillis))}", color = Grey, fontSize = 13.sp)
            if (p.price.isNotBlank()) Text("ราคาที่ต้องการ: ${p.price}", fontSize = 13.sp)
            Text(
                if (urlOk) "✔ ลิงก์พร้อมใช้งาน" else "✖ ลิงก์ไม่ถูกต้อง",
                color = if (urlOk) Green else MaterialTheme.colorScheme.error, fontSize = 12.sp
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (p.armed) {
                    OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f)) { Text("Stop") }
                } else {
                    Button(
                        onClick = onStart, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Orange)
                    ) { Text("Start") }
                }
                OutlinedButton(onClick = onOpen, modifier = Modifier.weight(1f)) { Text("เปิดทันที") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onEdit) { Text("Edit") }
                TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun ProductDialog(initial: Product?, onDismiss: () -> Unit, onSave: (Product) -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var url by remember { mutableStateOf(initial?.url ?: "") }
    var price by remember { mutableStateOf(initial?.price ?: "") }
    var startMs by remember {
        mutableLongStateOf(
            initial?.startTimeMillis ?: Calendar.getInstance().apply {
                timeInMillis = Clock.now() + 3_600_000
                set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        )
    }
    var secText by remember {
        mutableStateOf(Calendar.getInstance().apply { timeInMillis = startMs }.get(Calendar.SECOND).toString())
    }
    var error by remember { mutableStateOf<String?>(null) }
    val dateFmt = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(if (initial == null) "เพิ่มสินค้า" else "แก้ไขสินค้า") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("ชื่อสินค้า") }, singleLine = true)
                OutlinedTextField(url, { url = it }, label = { Text("URL สินค้า Shopee") }, maxLines = 3)
                OutlinedTextField(price, { price = it }, label = { Text("ราคาที่ต้องการ") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val c = Calendar.getInstance().apply { timeInMillis = startMs }
                        DatePickerDialog(ctx, { _, y, mo, d ->
                            startMs = Calendar.getInstance().apply {
                                timeInMillis = startMs; set(y, mo, d)
                            }.timeInMillis
                        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
                    }) { Text(dateFmt.format(Date(startMs))) }
                    OutlinedButton(onClick = {
                        val c = Calendar.getInstance().apply { timeInMillis = startMs }
                        TimePickerDialog(ctx, { _, hh, mm ->
                            startMs = Calendar.getInstance().apply {
                                timeInMillis = startMs
                                set(Calendar.HOUR_OF_DAY, hh); set(Calendar.MINUTE, mm)
                            }.timeInMillis
                        }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
                    }) { Text(timeFmt.format(Date(startMs))) }
                }
                OutlinedTextField(
                    secText, { secText = it.filter(Char::isDigit).take(2) },
                    label = { Text("วินาที (0-59)") }, singleLine = true
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = Orange),
                onClick = {
                    when {
                        name.isBlank() -> error = "กรุณาตั้งชื่อสินค้า"
                        !ProductLauncher.isValidUrl(url) -> error = "URL ต้องเป็นลิงก์ Shopee"
                        else -> {
                            val sec = (secText.toIntOrNull() ?: 0).coerceIn(0, 59)
                            val start = Calendar.getInstance().apply {
                                timeInMillis = startMs
                                set(Calendar.SECOND, sec); set(Calendar.MILLISECOND, 0)
                            }.timeInMillis
                            onSave(
                                Product(
                                    id = initial?.id ?: 0, name = name.trim(), url = url.trim(),
                                    price = price.trim(), startTimeMillis = start
                                )
                            )
                        }
                    }
                }
            ) { Text("บันทึก") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ยกเลิก") } }
    )
}

@Composable
private fun AutoBuyCard() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(AutoBuy.isEnabled(ctx)) }
    var granted by remember { mutableStateOf(AutoBuy.isServiceEnabled(ctx)) }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) granted = AutoBuy.isServiceEnabled(ctx)
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("กดสั่งซื้ออัตโนมัติ", fontWeight = FontWeight.Bold)
                    Text("กดซื้อใน Shopee ให้หลังเปิดหน้าสินค้า (หยุดก่อนขั้นจ่ายเงิน)", color = Grey, fontSize = 12.sp)
                }
                Switch(checked = on, onCheckedChange = { on = it; AutoBuy.setEnabled(ctx, it) })
            }
            if (on && !granted) {
                Button(
                    onClick = { AutoBuy.openAccessibilitySettings(ctx) },
                    colors = ButtonDefaults.buttonColors(containerColor = Orange)
                ) { Text("เปิดสิทธิ์ Accessibility (ทำครั้งเดียว)") }
            } else if (on) {
                Text("พร้อมใช้งาน", color = Green, fontSize = 12.sp)
            }
        }
    }
}
