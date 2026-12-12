package com.autotext.assistant.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.autotext.assistant.model.AppJson
import com.autotext.assistant.model.Profile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.util.UUID

object Store {
    val profiles = MutableStateFlow<List<Profile>>(emptyList())
    val activeId = MutableStateFlow("")
    val templates = MutableStateFlow<List<String>>(emptyList())
    private var loaded = false

    private fun file(ctx: Context) = File(ctx.filesDir, "profiles.json")
    private fun tplDir(ctx: Context) = File(ctx.filesDir, "templates").also { it.mkdirs() }

    @Synchronized
    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val list = try {
            if (file(ctx).exists()) AppJson.decodeFromString(ListSerializer(Profile.serializer()), file(ctx).readText()) else emptyList()
        } catch (e: Exception) { emptyList() }
        val final = list.ifEmpty { listOf(Profile(id = "default", name = "Default")) }
        profiles.value = final
        activeId.value = ctx.getSharedPreferences("s", 0).getString("active", null)?.takeIf { id -> final.any { it.id == id } } ?: final.first().id
        refreshTemplates(ctx)
    }

    private fun save(ctx: Context) {
        try { file(ctx).writeText(AppJson.encodeToString(ListSerializer(Profile.serializer()), profiles.value)) } catch (_: Exception) {}
        ctx.getSharedPreferences("s", 0).edit().putString("active", activeId.value).apply()
    }

    fun active(): Profile = profiles.value.firstOrNull { it.id == activeId.value } ?: profiles.value.first()

    fun setActive(ctx: Context, id: String) { activeId.value = id; save(ctx) }
    fun update(ctx: Context, p: Profile) { profiles.value = profiles.value.map { if (it.id == p.id) p else it }; save(ctx) }
    fun add(ctx: Context, p: Profile) { profiles.value = profiles.value + p; save(ctx) }
    fun remove(ctx: Context, id: String) {
        if (profiles.value.size <= 1) return
        profiles.value = profiles.value.filter { it.id != id }
        if (activeId.value == id) activeId.value = profiles.value.first().id
        save(ctx)
    }

    fun exportJson(): String = AppJson.encodeToString(ListSerializer(Profile.serializer()), profiles.value)

    /** นำเข้า JSON (รายการโปรไฟล์ หรือโปรไฟล์เดียว) คืนจำนวนที่นำเข้า, -1 ถ้าไฟล์ไม่ถูกต้อง */
    fun importJson(ctx: Context, text: String): Int = try {
        val list = try { AppJson.decodeFromString(ListSerializer(Profile.serializer()), text) }
        catch (e: Exception) { listOf(AppJson.decodeFromString(Profile.serializer(), text)) }
        val fresh = list.map { it.copy(id = UUID.randomUUID().toString()) }
        profiles.value = profiles.value + fresh
        save(ctx)
        fresh.size
    } catch (e: Exception) { -1 }

    fun refreshTemplates(ctx: Context) {
        templates.value = tplDir(ctx).listFiles()?.filter { it.extension == "png" }?.map { it.nameWithoutExtension }?.sorted() ?: emptyList()
    }
    fun saveTemplate(ctx: Context, bmp: Bitmap, name: String) {
        File(tplDir(ctx), "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        refreshTemplates(ctx)
    }
    fun loadTemplate(ctx: Context, name: String): Bitmap? =
        File(tplDir(ctx), "$name.png").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
    fun deleteTemplate(ctx: Context, name: String) { File(tplDir(ctx), "$name.png").delete(); refreshTemplates(ctx) }
}
