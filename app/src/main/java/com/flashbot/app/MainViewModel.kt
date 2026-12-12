package com.flashbot.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    private val dao = AppDatabase.get(app).productDao()
    private val firing = mutableSetOf<Long>()

    val products = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Saving (new or edited) always disarms: the user re-starts it explicitly. */
    fun save(p: Product) = viewModelScope.launch {
        if (p.id != 0L) Scheduler.cancel(ctx, p.id)
        firing.remove(p.id)
        dao.upsert(p.copy(armed = false, launched = false))
    }

    fun delete(p: Product) = viewModelScope.launch {
        Scheduler.cancel(ctx, p.id)
        dao.delete(p)
    }

    /** Returns an error message, or null on success. */
    fun start(p: Product): String? {
        if (!ProductLauncher.isValidUrl(p.url)) return "URL สินค้า Shopee ไม่ถูกต้อง"
        if (p.startTimeMillis <= Clock.now() + 1000) return "เวลาเริ่มขายผ่านไปแล้ว กรุณาแก้ไขเวลา"
        viewModelScope.launch {
            firing.remove(p.id)
            val u = p.copy(armed = true, launched = false)
            dao.upsert(u)
            Scheduler.schedule(ctx, u)
        }
        return null
    }

    fun stop(p: Product) = viewModelScope.launch {
        Scheduler.cancel(ctx, p.id)
        dao.upsert(p.copy(armed = false))
    }

    fun openNow(p: Product): Boolean = ProductLauncher.open(ctx, p.url)

    /** Called by the foreground countdown loop the instant the start time is reached. */
    fun fireForeground(p: Product) {
        if (!firing.add(p.id)) return
        viewModelScope.launch {
            Scheduler.cancel(ctx, p.id)
            dao.upsert(p.copy(armed = false, launched = true))
            ProductLauncher.open(ctx, p.url)
        }
    }
}
