package com.flashbot.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

const val EXTRA_ID = "product_id"
const val ACTION_LAUNCH = "com.flashbot.LAUNCH"
const val ACTION_WARN = "com.flashbot.WARN"
const val WARN_BEFORE_MS = 10_000L

object Scheduler {
    private fun alarmPi(ctx: Context, id: Long, action: String, req: Int): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, req,
            Intent(ctx, AlarmReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** setAlarmClock is exempt from Doze and needs no SCHEDULE_EXACT_ALARM permission. */
    fun schedule(ctx: Context, p: Product) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val show = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        am.setAlarmClock(
            AlarmManager.AlarmClockInfo(p.startTimeMillis, show),
            alarmPi(ctx, p.id, ACTION_LAUNCH, (p.id * 2).toInt())
        )
        val warnAt = p.startTimeMillis - WARN_BEFORE_MS
        if (warnAt > System.currentTimeMillis()) {
            am.setAlarmClock(
                AlarmManager.AlarmClockInfo(warnAt, show),
                alarmPi(ctx, p.id, ACTION_WARN, (p.id * 2 + 1).toInt())
            )
        }
    }

    fun cancel(ctx: Context, id: Long) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(alarmPi(ctx, id, ACTION_LAUNCH, (id * 2).toInt()))
        am.cancel(alarmPi(ctx, id, ACTION_WARN, (id * 2 + 1).toInt()))
    }
}

object Notif {
    private const val CH_WARN = "flashbot_warn"
    private const val CH_LAUNCH = "flashbot_launch"

    private fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CH_WARN, "แจ้งเตือนก่อนเริ่มขาย", NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_LAUNCH, "ถึงเวลาเปิดสินค้า", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    private fun post(ctx: Context, id: Int, n: android.app.Notification) {
        try { NotificationManagerCompat.from(ctx).notify(id, n) } catch (_: SecurityException) {}
    }

    fun warn(ctx: Context, p: Product) {
        ensureChannels(ctx)
        val open = PendingIntent.getActivity(
            ctx, p.id.toInt(), Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, CH_WARN)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("อีก 10 วินาที: ${p.name}")
            .setContentText("เตรียมตัวให้พร้อม Flash Sale กำลังจะเริ่ม")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        post(ctx, (p.id * 2 + 1).toInt(), n)
    }

    fun launch(ctx: Context, p: Product) {
        ensureChannels(ctx)
        val open = PendingIntent.getActivity(
            ctx, p.id.toInt(), ProductLauncher.buildIntent(p.url),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, CH_LAUNCH)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("ถึงเวลาแล้ว: ${p.name}")
            .setContentText("แตะเพื่อเปิดหน้าสินค้าใน Shopee")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .build()
        post(ctx, (p.id * 2).toInt(), n)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        if (id < 0) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.get(ctx).productDao()
                val p = dao.getById(id)
                if (p != null && p.armed) {
                    when (intent.action) {
                        ACTION_WARN -> Notif.warn(ctx, p)
                        ACTION_LAUNCH -> {
                            dao.upsert(p.copy(armed = false, launched = true))
                            AutoBuy.arm(ctx)
                            Notif.launch(ctx, p)
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val now = System.currentTimeMillis()
                AppDatabase.get(ctx).productDao().getAll()
                    .filter { it.armed && it.startTimeMillis > now }
                    .forEach { Scheduler.schedule(ctx, it) }
            } finally {
                pending.finish()
            }
        }
    }
}
