package com.smartmacro.app.engine

import com.smartmacro.app.data.MacroAction
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.*

data class PlayState(val running: Boolean = false, val paused: Boolean = false, val name: String = "",
                     val index: Int = 0, val total: Int = 0, val loop: Int = 0, val loops: Int = 0)
data class Crop(val b64: String, val x: Int, val y: Int, val w: Int, val h: Int)

object MacroRuntime {
    val recorded = MutableStateFlow<List<MacroAction>>(emptyList())
    val recording = MutableStateFlow(false)
    val playState = MutableStateFlow(PlayState())
    val log = MutableStateFlow<List<String>>(emptyList())
    val pendingCrop = MutableStateFlow<Crop?>(null)
    val lastTest = MutableStateFlow("")
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    /** level: I, W, E */
    fun log(msg: String, level: String = "I") {
        when (level) { "E" -> Logger.e(msg); "W" -> Logger.w(msg); else -> Logger.i(msg) }
        val mark = when (level) { "E" -> "❌ "; "W" -> "⚠ "; else -> "" }
        log.value = (log.value + "${fmt.format(Date())}  $mark$msg").takeLast(200)
    }
}
