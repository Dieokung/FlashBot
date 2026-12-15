package com.aismart.summarypro.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TaskItem(val title: String, val date: String, val time: String)

fun parseStrings(json: String): List<String> = try {
    val a = JSONArray(json)
    (0 until a.length()).map { a.getString(it) }
} catch (e: Exception) { emptyList() }

fun parseTasks(json: String): List<TaskItem> = try {
    val a = JSONArray(json)
    (0 until a.length()).map {
        val o = a.getJSONObject(it)
        TaskItem(o.optString("title"), o.optString("date"), o.optString("time"))
    }
} catch (e: Exception) { emptyList() }

fun fmtTime(ms: Long): String =
    SimpleDateFormat("d MMM HH:mm", Locale("th", "TH")).format(Date(ms))

fun isoNow(): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date())

fun isoTime(ms: Long): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date(ms))

fun JSONObject.strOrEmpty(key: String): String =
    if (isNull(key)) "" else optString(key, "")
