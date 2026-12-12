package com.autotext.assistant.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

val AppJson = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

data class Bounds(val l: Int, val t: Int, val r: Int, val b: Int) {
    val cx: Int get() = (l + r) / 2
    val cy: Int get() = (t + b) / 2
    fun scaled(f: Float) = Bounds((l * f).toInt(), (t * f).toInt(), (r * f).toInt(), (b * f).toInt())
}

data class Hit(val text: String, val box: Bounds)

@Serializable enum class MatchMode { EXACT, PARTIAL }
@Serializable enum class Logic { AND, OR }

@Serializable
enum class ScanMode(val intervalMs: Long, val scale: Float) {
    BALANCED(800, 0.75f), FAST(400, 0.5f), PRECISION(1200, 1f)
}

@Serializable
data class Rule(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "กฎใหม่",
    val enabled: Boolean = true,
    val priority: Int = 0,
    val texts: List<String> = emptyList(),
    val images: List<String> = emptyList(),
    val matchMode: MatchMode = MatchMode.PARTIAL,
    val logic: Logic = Logic.OR,
    val delayMs: Long = 300,
    val cooldownMs: Long = 2000,
    val repeatLimit: Int = 0,
    val imageThreshold: Double = 0.85,
    val tap: Boolean = true,
)

@Serializable
data class Profile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Default",
    val rules: List<Rule> = emptyList(),
    val mode: ScanMode = ScanMode.BALANCED,
    val timeoutMs: Long = 0,
)
