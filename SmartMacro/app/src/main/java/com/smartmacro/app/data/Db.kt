package com.smartmacro.app.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

object ActionType {
    const val TAP = "TAP"; const val LONG_PRESS = "LONG_PRESS"; const val SWIPE = "SWIPE"; const val WAIT = "WAIT"
    const val FIND_IMAGE = "FIND_IMAGE"; const val FIND_TEXT = "FIND_TEXT"
    const val IF_IMAGE = "IF_IMAGE"; const val IF_TEXT = "IF_TEXT"
    const val REPEAT = "REPEAT"; const val STOP = "STOP"; const val KEY = "KEY"
    val IMAGE = setOf(FIND_IMAGE, IF_IMAGE)
    val TEXT = setOf(FIND_TEXT, IF_TEXT)
    val TOUCH = setOf(TAP, LONG_PRESS, SWIPE)
}

/**
 * gotoFound / gotoMissing: -1 = ไปคำสั่งถัดไป, 0 = หยุด Macro, n>=1 = ไปคำสั่งลำดับที่ n
 * FIND_*: รอจนพบ (ภายใน timeoutMs) ถ้าไม่พบและ gotoMissing = -1 จะหยุด Macro
 * IF_*: ตรวจครั้งเดียว (หรือรอ timeoutMs) แล้วแตกแขนงตาม gotoFound / gotoMissing
 * REPEAT: วนกลับไปคำสั่ง gotoFound จำนวน count ครั้ง
 */
data class MacroAction(
    val type: String,
    val x: Float = 0f, val y: Float = 0f,
    val x2: Float = 0f, val y2: Float = 0f,
    val durationMs: Long = 50,
    val delayMs: Long = 0,
    val imageB64: String = "", val text: String = "",
    val threshold: Float = 0.85f, val timeoutMs: Long = 0,
    val tapOnFound: Boolean = false,
    val gotoFound: Int = -1, val gotoMissing: Int = -1, val count: Int = 0,
    val roiX: Float = 0f, val roiY: Float = 0f, val roiW: Float = 0f, val roiH: Float = 0f,
    val keyCode: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().put("type", type).put("x", x.toDouble()).put("y", y.toDouble())
        .put("x2", x2.toDouble()).put("y2", y2.toDouble()).put("durationMs", durationMs).put("delayMs", delayMs)
        .put("imageB64", imageB64).put("text", text).put("threshold", threshold.toDouble()).put("timeoutMs", timeoutMs)
        .put("tapOnFound", tapOnFound).put("gotoFound", gotoFound).put("gotoMissing", gotoMissing).put("count", count)
        .put("roiX", roiX.toDouble()).put("roiY", roiY.toDouble()).put("roiW", roiW.toDouble()).put("roiH", roiH.toDouble()).put("keyCode", keyCode)

    companion object {
        fun fromJson(o: JSONObject) = MacroAction(
            o.getString("type"), o.optDouble("x", 0.0).toFloat(), o.optDouble("y", 0.0).toFloat(),
            o.optDouble("x2", 0.0).toFloat(), o.optDouble("y2", 0.0).toFloat(),
            o.optLong("durationMs", 50), o.optLong("delayMs", 0),
            o.optString("imageB64", ""), o.optString("text", ""),
            o.optDouble("threshold", 0.85).toFloat(), o.optLong("timeoutMs", 0),
            o.optBoolean("tapOnFound", false), o.optInt("gotoFound", -1), o.optInt("gotoMissing", -1), o.optInt("count", 0),
            o.optDouble("roiX", 0.0).toFloat(), o.optDouble("roiY", 0.0).toFloat(),
            o.optDouble("roiW", 0.0).toFloat(), o.optDouble("roiH", 0.0).toFloat(),
            o.optInt("keyCode", 0)
        )
        fun listToJson(l: List<MacroAction>): String = JSONArray().apply { l.forEach { put(it.toJson()) } }.toString()
        fun listFromJson(s: String): List<MacroAction> {
            val a = JSONArray(s); return (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
        }
    }
}

@Entity(tableName = "macros")
data class MacroEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, val game: String, val description: String = "", val icon: String = "🎮",
    val actionsJson: String, val actionCount: Int,
    val favorite: Boolean = false, val loops: Int = 1, val speed: Float = 1f,
    val createdAt: Long = System.currentTimeMillis(), val lastPlayedAt: Long = 0
) {
    fun actions(): List<MacroAction> = MacroAction.listFromJson(actionsJson)

    fun toExportJson(): String = JSONObject().put("name", name).put("game", game).put("description", description)
        .put("icon", icon).put("loops", loops).put("speed", speed.toDouble())
        .put("actions", JSONArray(actionsJson)).toString(2)

    companion object {
        fun fromExportJson(s: String): MacroEntity {
            val o = JSONObject(s); val arr = o.getJSONArray("actions")
            MacroAction.listFromJson(arr.toString())
            return MacroEntity(name = o.getString("name"), game = o.optString("game", ""),
                description = o.optString("description", ""), icon = o.optString("icon", "🎮"),
                actionsJson = arr.toString(), actionCount = arr.length(),
                loops = o.optInt("loops", 1), speed = o.optDouble("speed", 1.0).toFloat())
        }
    }
}

@Entity(tableName = "runs")
data class RunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val macroName: String, val startedAt: Long, val durationMs: Long, val status: String
)

@Dao
interface MacroDao {
    @Query("SELECT * FROM macros ORDER BY favorite DESC, createdAt DESC") fun observeAll(): Flow<List<MacroEntity>>
    @Insert suspend fun insert(m: MacroEntity): Long
    @Update suspend fun update(m: MacroEntity)
    @Delete suspend fun delete(m: MacroEntity)
    @Query("SELECT COUNT(*) FROM macros") suspend fun count(): Int
    @Query("SELECT * FROM macros") suspend fun all(): List<MacroEntity>
}

@Entity(tableName = "game_profiles")
data class GameProfileEntity(
    @PrimaryKey val name: String,
    val packageName: String,
    val notes: String
)

@Dao
interface GameDao {
    @Query("SELECT * FROM game_profiles ORDER BY name") fun observeAll(): Flow<List<GameProfileEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(g: GameProfileEntity)
    @Delete suspend fun delete(g: GameProfileEntity)
}

@Dao
interface RunDao {
    @Query("SELECT * FROM runs ORDER BY startedAt DESC LIMIT 100") fun observeRecent(): Flow<List<RunEntity>>
    @Insert suspend fun insert(r: RunEntity): Long
    @Query("DELETE FROM runs") suspend fun clear()
}

@Database(entities = [MacroEntity::class, RunEntity::class, GameProfileEntity::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun macroDao(): MacroDao
    abstract fun runDao(): RunDao
    abstract fun gameDao(): GameDao
    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `runs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `macroName` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, `status` TEXT NOT NULL)")
            }
        }
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `game_profiles` (`name` TEXT NOT NULL, `packageName` TEXT NOT NULL, `notes` TEXT NOT NULL, PRIMARY KEY(`name`))")
            }
        }
        @Volatile private var inst: AppDatabase? = null
        fun get(c: Context): AppDatabase = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(c.applicationContext, AppDatabase::class.java, "smartmacro.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { inst = it }
        }
    }
}
