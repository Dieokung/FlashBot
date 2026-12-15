package com.aismart.summarypro.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

data class AppSettings(
    val monitoring: Boolean = false,
    val aiConsent: Boolean = false,
    val allowedApps: Set<String> = emptySet(),
    val backendUrl: String = "",
    val token: String = "",
    val onlyImportant: Boolean = false,
    val popupEnabled: Boolean = true,
    val popupSize: Int = 1,
    val popupX: Int = 0,
    val popupY: Int = 160,
    val showOnLock: Boolean = false,
    val translateTo: String = "",
    val replies: Boolean = true,
    val batchSize: Int = 30,
    val delaySec: Int = 30,
    val retentionHours: Int = 24
)

object K {
    val monitoring = booleanPreferencesKey("monitoring")
    val consent = booleanPreferencesKey("consent")
    val apps = stringSetPreferencesKey("apps")
    val url = stringPreferencesKey("url")
    val token = stringPreferencesKey("token")
    val onlyImportant = booleanPreferencesKey("only_important")
    val popupEnabled = booleanPreferencesKey("popup_enabled")
    val popupSize = intPreferencesKey("popup_size")
    val popupX = intPreferencesKey("popup_x")
    val popupY = intPreferencesKey("popup_y")
    val showOnLock = booleanPreferencesKey("show_on_lock")
    val translateTo = stringPreferencesKey("translate_to")
    val replies = booleanPreferencesKey("replies")
    val batch = intPreferencesKey("batch")
    val delay = intPreferencesKey("delay")
    val retention = intPreferencesKey("retention")
}

class Prefs(ctx: Context) {
    private val app = ctx.applicationContext

    val flow: Flow<AppSettings> = app.dataStore.data.map { p ->
        AppSettings(
            monitoring = p[K.monitoring] ?: false,
            aiConsent = p[K.consent] ?: false,
            allowedApps = p[K.apps] ?: emptySet(),
            backendUrl = p[K.url] ?: "",
            token = p[K.token] ?: "",
            onlyImportant = p[K.onlyImportant] ?: false,
            popupEnabled = p[K.popupEnabled] ?: true,
            popupSize = p[K.popupSize] ?: 1,
            popupX = p[K.popupX] ?: 0,
            popupY = p[K.popupY] ?: 160,
            showOnLock = p[K.showOnLock] ?: false,
            translateTo = p[K.translateTo] ?: "",
            replies = p[K.replies] ?: true,
            batchSize = p[K.batch] ?: 30,
            delaySec = p[K.delay] ?: 30,
            retentionHours = p[K.retention] ?: 24
        )
    }

    suspend fun current(): AppSettings = flow.first()

    suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        app.dataStore.edit { it[key] = value }
    }

    suspend fun edit(block: (MutablePreferences) -> Unit) {
        app.dataStore.edit { block(it) }
    }
}
