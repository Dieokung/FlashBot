package com.aismart.summarypro.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

enum class AiState { CHECKING, ONLINE, OFFLINE, BAD_TOKEN, NOT_CONFIGURED }

class HttpError(val code: Int, message: String) : Exception(message)

data class AiGroup(
    val id: String,
    val summary: String,
    val importance: Int,
    val replies: List<String>,
    val translation: String
)

data class AiTask(val groupId: String, val title: String, val date: String, val time: String)
data class AiResult(val groups: List<AiGroup>, val tasks: List<AiTask>)

object AiClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(70, TimeUnit.SECONDS)
        .build()
    private val JSON = "application/json; charset=utf-8".toMediaType()

    private fun base(url: String) = url.trim().trimEnd('/')

    suspend fun health(url: String, token: String): AiState = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext AiState.NOT_CONFIGURED
        try {
            val req = Request.Builder().url(base(url) + "/health")
                .header("x-app-token", token).build()
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@use AiState.OFFLINE
                val o = JSONObject(r.body?.string().orEmpty())
                if (!o.optBoolean("ok")) AiState.OFFLINE
                else if (!o.optBoolean("auth")) AiState.BAD_TOKEN
                else AiState.ONLINE
            }
        } catch (e: Exception) {
            AiState.OFFLINE
        }
    }

    /** IOException = ปัญหาเครือข่าย (ลองใหม่ได้), HttpError/JSONException = ปัญหาอื่น */
    suspend fun summarize(s: AppSettings, msgs: List<MessageEntity>): AiResult =
        withContext(Dispatchers.IO) {
            val groups = JSONArray()
            msgs.groupBy { it.pkg }.forEach { (pkg, list) ->
                val ms = JSONArray()
                list.forEach {
                    ms.put(JSONObject().put("sender", it.sender).put("text", it.text).put("time", isoTime(it.postTime)))
                }
                groups.put(JSONObject().put("id", pkg).put("app", list.first().appLabel).put("messages", ms))
            }
            val body = JSONObject()
                .put("now", isoNow())
                .put("options", JSONObject()
                    .put("translateTo", s.translateTo)
                    .put("replies", s.replies)
                    .put("locale", "th"))
                .put("groups", groups)

            val req = Request.Builder().url(base(s.backendUrl) + "/v1/summarize")
                .header("x-app-token", s.token)
                .post(body.toString().toRequestBody(JSON)).build()

            http.newCall(req).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (!r.isSuccessful) throw HttpError(r.code, "HTTP ${r.code}")
                val o = JSONObject(text)
                val outGroups = mutableListOf<AiGroup>()
                val ga = o.getJSONArray("groups")
                for (i in 0 until ga.length()) {
                    val g = ga.getJSONObject(i)
                    val rep = g.optJSONArray("replies") ?: JSONArray()
                    outGroups += AiGroup(
                        id = g.getString("id"),
                        summary = g.optString("summary"),
                        importance = g.optInt("importance", 0).coerceIn(0, 2),
                        replies = (0 until rep.length()).map { rep.optString(it) },
                        translation = g.strOrEmpty("translation")
                    )
                }
                val outTasks = mutableListOf<AiTask>()
                val ta = o.optJSONArray("tasks") ?: JSONArray()
                for (i in 0 until ta.length()) {
                    val t = ta.getJSONObject(i)
                    outTasks += AiTask(t.optString("groupId"), t.optString("title"), t.strOrEmpty("date"), t.strOrEmpty("time"))
                }
                AiResult(outGroups, outTasks)
            }
        }
}
