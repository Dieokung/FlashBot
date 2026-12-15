package com.aismart.summarypro

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aismart.summarypro.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AppInfo(val pkg: String, val label: String)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    private val dao = AppDb.get(ctx).dao()
    val prefs = Prefs(ctx)

    val settings: StateFlow<AppSettings?> =
        prefs.flow.map<AppSettings, AppSettings?> { it }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val share = SharingStarted.WhileSubscribed(5_000)

    val total = dao.totalCount().stateIn(viewModelScope, share, 0)
    val done = dao.doneCount().stateIn(viewModelScope, share, 0)
    val pending = dao.pendingCount().stateIn(viewModelScope, share, 0)
    val failed = dao.failedCount().stateIn(viewModelScope, share, 0)
    val queue = dao.recentMessages().stateIn(viewModelScope, share, emptyList())
    val summaries: StateFlow<List<SummaryEntity>?> =
        dao.summaries().map<List<SummaryEntity>, List<SummaryEntity>?> { it }
            .stateIn(viewModelScope, share, null)
    val latest: StateFlow<List<SummaryEntity>?> =
        dao.latest().map<List<SummaryEntity>, List<SummaryEntity>?> { it }
            .stateIn(viewModelScope, share, null)

    val aiState = MutableStateFlow(AiState.CHECKING)
    val listenerGranted = MutableStateFlow(false)
    val overlayGranted = MutableStateFlow(false)
    val notifGranted = MutableStateFlow(false)
    val apps = MutableStateFlow<List<AppInfo>?>(null)

    init {
        refreshPermissions()
        checkAi()
    }

    fun refreshPermissions() {
        listenerGranted.value = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
        overlayGranted.value = Settings.canDrawOverlays(ctx)
        notifGranted.value = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    private var lastCheck = 0L

    /** force=false: ข้ามถ้าเพิ่งตรวจไปไม่ถึง 60 วินาที (ประหยัดเครือข่าย/แบตเตอรี่) */
    fun checkAi(force: Boolean = true) {
        val now = System.currentTimeMillis()
        if (!force && now - lastCheck < 60_000) return
        lastCheck = now
        viewModelScope.launch {
            aiState.value = AiState.CHECKING
            val s = prefs.current()
            aiState.value = AiClient.health(s.backendUrl, s.token)
        }
    }

    /** โหลดรายชื่อแอปเมื่อจำเป็นเท่านั้น (หน้าเลือกแอป/ความเป็นส่วนตัว) */
    fun ensureApps() {
        if (apps.value != null) return
        viewModelScope.launch {
            apps.value = withContext(Dispatchers.IO) {
                val pm = ctx.packageManager
                val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                pm.queryIntentActivities(i, 0)
                    .map { AppInfo(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
                    .filter { it.pkg != ctx.packageName }
                    .distinctBy { it.pkg }
                    .sortedBy { it.label.lowercase() }
            }
        }
    }

    fun <T> put(key: Preferences.Key<T>, v: T) { viewModelScope.launch { prefs.set(key, v) } }

    fun setMonitoring(on: Boolean) {
        viewModelScope.launch {
            prefs.set(K.monitoring, on)
            if (on) kickIfPending() else PopupController.dismissNow()
        }
    }

    fun setConsent(on: Boolean) {
        viewModelScope.launch {
            prefs.set(K.consent, on)
            if (on) kickIfPending() else SummaryScheduler.cancel(ctx)
        }
    }

    private suspend fun kickIfPending() {
        if (dao.waitingCount() > 0) SummaryScheduler.schedule(ctx, 0)
    }

    fun toggleApp(pkg: String) {
        viewModelScope.launch {
            val cur = prefs.current().allowedApps
            prefs.set(K.apps, if (pkg in cur) cur - pkg else cur + pkg)
        }
    }

    fun saveBackend(url: String, token: String) {
        viewModelScope.launch {
            prefs.edit { it[K.url] = url; it[K.token] = token }
            checkAi()
        }
    }

    fun processNow() { SummaryScheduler.schedule(ctx, 0) }

    fun retryFailed() {
        viewModelScope.launch {
            dao.retryFailed()
            SummaryScheduler.schedule(ctx, 0)
        }
    }

    fun togglePin(id: Long) { viewModelScope.launch { dao.togglePin(id) } }
    fun deleteSummary(id: Long) { viewModelScope.launch { dao.deleteSummary(id) } }

    fun clearAll() {
        viewModelScope.launch {
            SummaryScheduler.cancel(ctx)
            dao.clearMessages()
            dao.clearSummaries()
        }
    }

    /** หยุดทันที: ปิดการอ่าน ปิดการส่งไป AI ยกเลิกงานที่รออยู่ ปิด Popup */
    fun emergencyStop() {
        viewModelScope.launch {
            prefs.edit { it[K.monitoring] = false; it[K.consent] = false }
            SummaryScheduler.cancel(ctx)
            dao.resetProcessing()
            PopupController.dismissNow()
        }
    }

    fun previewPopup() { viewModelScope.launch(Dispatchers.IO) { PopupController.showIfNeeded(ctx, force = true) } }

    fun resetPopupPosition() {
        viewModelScope.launch { prefs.edit { it[K.popupX] = 0; it[K.popupY] = 160 } }
    }
}
