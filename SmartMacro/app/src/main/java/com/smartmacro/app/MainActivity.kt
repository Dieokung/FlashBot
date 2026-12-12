package com.smartmacro.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.smartmacro.app.data.MacroEntity
import com.smartmacro.app.engine.Logger
import com.smartmacro.app.engine.MacroAccessibilityService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF7C9CFF), background = Color(0xFF12141C), surface = Color(0xFF1C1F2B))) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { App() }
            }
        }
    }
}

val ICONS = listOf("🎮", "⚔️", "🏰", "🧟", "🚗", "⚽", "🎯", "🧩", "🃏", "🌾", "💰", "🔁", "🤖", "⚡", "📱", "🎲", "🧠", "🛡️")

fun toast(c: Context, s: String) = Toast.makeText(c, s, Toast.LENGTH_SHORT).show()
fun Context.share(text: String) = startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }, "ส่งออก"))
fun b64ToImage(b64: String) = runCatching {
    val b = Base64.decode(b64, Base64.DEFAULT); BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()
}.getOrNull()

fun readText(ctx: Context, uri: Uri): String? = try {
    ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
} catch (e: Exception) { Logger.e("อ่านไฟล์ไม่สำเร็จ", e); null }

fun writeText(ctx: Context, uri: Uri, text: String): Boolean = try {
    ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(text) }; true
} catch (e: Exception) { Logger.e("เขียนไฟล์ไม่สำเร็จ", e); false }

fun playMacro(ctx: Context, vm: MacroViewModel, m: MacroEntity, startDelayMs: Long = 1500) {
    val s = MacroAccessibilityService.instance
    if (s == null) { toast(ctx, "ยังไม่ได้เปิด Accessibility (ไปที่ Settings)"); return }
    try { s.startPlayback(m.name, m.actions(), m.loops, m.speed, startDelayMs) } catch (e: Exception) { Logger.e("เล่น Macro ไม่ได้", e); toast(ctx, "เล่นไม่ได้: ${e.message}"); return }
    vm.markPlayed(m)
    (ctx as? Activity)?.moveTaskToBack(true)
}

@Composable
fun App(vm: MacroViewModel = viewModel()) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    val titles = listOf("Dashboard", "Library", "Recorder", "Smart", "Editor", "Games", "History", "Settings")
    LaunchedEffect(Unit) { vm.errors.collect { toast(ctx, it) } }
    Scaffold(topBar = {
        ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
            titles.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
        }
    }, floatingActionButton = {
        if (tab == 0 || tab == 1) ExtendedFloatingActionButton(onClick = { tab = 2 }) { Text("+ Create Macro") }
    }) { pad -> Box(Modifier.padding(pad).padding(12.dp)) {
        when (tab) {
            0 -> DashboardScreen(vm) { tab = it }
            1 -> LibraryScreen(vm)
            2 -> RecorderScreen(vm) { tab = 1 }
            3 -> SmartScreen { tab = 1 }
            4 -> EditorScreen(vm)
            5 -> GamesScreen(vm)
            6 -> HistoryScreen(vm)
            else -> SettingsScreen(vm)
        }
    } }
}
