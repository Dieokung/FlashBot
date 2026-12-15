package com.aismart.summarypro

import android.content.Context
import androidx.work.*
import com.aismart.summarypro.data.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

object SummaryScheduler {
    private const val NAME = "summary"

    fun schedule(ctx: Context, delaySec: Long) {
        val req = OneTimeWorkRequestBuilder<SummaryWorker>()
            .setInitialDelay(delaySec, TimeUnit.SECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(ctx.applicationContext)
            .enqueueUniqueWork(NAME, ExistingWorkPolicy.KEEP, req)
    }

    fun cancel(ctx: Context) {
        WorkManager.getInstance(ctx.applicationContext).cancelUniqueWork(NAME)
    }
}

class SummaryWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val prefs = Prefs(applicationContext)
        val s = prefs.current()
        val dao = AppDb.get(applicationContext).dao()

        // ไม่ส่งข้อความไป AI จนกว่าผู้ใช้จะเปิดใช้งานและยอมรับ
        if (!s.monitoring || !s.aiConsent || s.backendUrl.isBlank()) return Result.success()

        dao.resetProcessing()

        while (true) {
            val batch = dao.waiting(s.batchSize)
            if (batch.isEmpty()) break
            val ids = batch.map { it.id }
            dao.setStatus(ids, Status.PROCESSING)

            val result = try {
                AiClient.summarize(s, batch)
            } catch (e: IOException) {
                // ออฟไลน์/เครือข่ายล่ม: เก็บข้อความไว้ ไม่นับจำนวนครั้งที่ล้มเหลว
                dao.setStatus(ids, Status.WAITING)
                return Result.retry()
            } catch (e: Exception) {
                dao.fail(ids, MAX_ATTEMPTS)
                return if (dao.waitingCount() > 0) Result.retry() else Result.success()
            }

            val byPkg = batch.groupBy { it.pkg }
            val handled = mutableSetOf<String>()
            for (g in result.groups) {
                val list = byPkg[g.id] ?: continue
                if (g.summary.isBlank()) continue
                val tasks = JSONArray()
                result.tasks.filter { it.groupId == g.id }.forEach {
                    tasks.put(JSONObject().put("title", it.title).put("date", it.date).put("time", it.time))
                }
                val sid = dao.insertSummary(
                    SummaryEntity(
                        createdAt = System.currentTimeMillis(),
                        pkg = g.id,
                        appLabel = list.first().appLabel,
                        text = g.summary,
                        importance = g.importance,
                        tasksJson = tasks.toString(),
                        repliesJson = JSONArray(g.replies).toString(),
                        translation = g.translation,
                        messageCount = list.size
                    )
                )
                dao.complete(list.map { it.id }, sid)
                handled += g.id
            }
            // กลุ่มที่ AI ไม่ได้ตอบกลับ นับเป็นความล้มเหลว
            byPkg.filterKeys { it !in handled }.values.forEach { dao.fail(it.map { m -> m.id }, MAX_ATTEMPTS) }
        }

        // ลบข้อความดิบที่สรุปเสร็จแล้วตามระยะเวลาที่ผู้ใช้ตั้ง
        dao.purgeDone(System.currentTimeMillis() - s.retentionHours * 3_600_000L)
        dao.purgeSummaries(System.currentTimeMillis() - SUMMARY_KEEP_DAYS * 86_400_000L)
        return Result.success()
    }

    companion object {
        const val MAX_ATTEMPTS = 3
        const val SUMMARY_KEEP_DAYS = 30L
    }
}
