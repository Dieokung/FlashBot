package com.aismart.summarypro.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

object Status {
    const val WAITING = 0
    const val PROCESSING = 1
    const val COMPLETED = 2
    const val FAILED = 3
}

@Entity(tableName = "messages", indices = [Index(value = ["hash"], unique = true)])
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pkg: String,
    val appLabel: String,
    val sender: String,
    val text: String,
    val postTime: Long,
    val hash: String,
    val status: Int = Status.WAITING,
    val attempts: Int = 0,
    val summaryId: Long? = null
)

@Entity(tableName = "summaries")
data class SummaryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val pkg: String,
    val appLabel: String,
    val text: String,
    val importance: Int,          // 0 ปกติ, 1 สำคัญ, 2 ด่วน
    val tasksJson: String,
    val repliesJson: String,
    val translation: String,
    val messageCount: Int,
    val pinned: Boolean = false,
    val seen: Boolean = false
)

@Dao
interface AppDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessage(m: MessageEntity): Long

    @Query("SELECT * FROM messages WHERE status = 0 ORDER BY postTime LIMIT :limit")
    suspend fun waiting(limit: Int): List<MessageEntity>

    @Query("SELECT COUNT(*) FROM messages WHERE status = 0")
    suspend fun waitingCount(): Int

    @Query("UPDATE messages SET status = :status WHERE id IN (:ids)")
    suspend fun setStatus(ids: List<Long>, status: Int)

    @Query("UPDATE messages SET status = 2, summaryId = :sid WHERE id IN (:ids)")
    suspend fun complete(ids: List<Long>, sid: Long)

    @Query("UPDATE messages SET status = CASE WHEN attempts + 1 >= :max THEN 3 ELSE 0 END, attempts = attempts + 1 WHERE id IN (:ids)")
    suspend fun fail(ids: List<Long>, max: Int)

    @Query("UPDATE messages SET status = 0, attempts = 0 WHERE status = 3")
    suspend fun retryFailed()

    @Query("UPDATE messages SET status = 0 WHERE status = 1")
    suspend fun resetProcessing()

    @Query("SELECT COUNT(*) FROM messages")
    fun totalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM messages WHERE status = 2")
    fun doneCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM messages WHERE status = 0 OR status = 1")
    fun pendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM messages WHERE status = 3")
    fun failedCount(): Flow<Int>

    @Query("SELECT * FROM messages ORDER BY postTime DESC LIMIT 100")
    fun recentMessages(): Flow<List<MessageEntity>>

    @Query("DELETE FROM messages WHERE status = 2 AND postTime < :before")
    suspend fun purgeDone(before: Long)

    @Insert
    suspend fun insertSummary(s: SummaryEntity): Long

    @Query("SELECT * FROM summaries ORDER BY pinned DESC, createdAt DESC")
    fun summaries(): Flow<List<SummaryEntity>>

    @Query("SELECT * FROM summaries ORDER BY createdAt DESC LIMIT 3")
    fun latest(): Flow<List<SummaryEntity>>

    @Query("SELECT * FROM summaries WHERE seen = 0 OR pinned = 1 ORDER BY pinned DESC, importance DESC, createdAt DESC LIMIT 30")
    suspend fun popupItems(): List<SummaryEntity>

    @Query("UPDATE summaries SET seen = 1 WHERE id IN (:ids)")
    suspend fun markSeen(ids: List<Long>)

    @Query("UPDATE summaries SET pinned = NOT pinned WHERE id = :id")
    suspend fun togglePin(id: Long)

    @Query("DELETE FROM summaries WHERE id = :id")
    suspend fun deleteSummary(id: Long)

    @Query("DELETE FROM summaries WHERE pinned = 0 AND createdAt < :before")
    suspend fun purgeSummaries(before: Long)

    @Query("DELETE FROM messages")
    suspend fun clearMessages()

    @Query("DELETE FROM summaries")
    suspend fun clearSummaries()
}

@Database(entities = [MessageEntity::class, SummaryEntity::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(ctx: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, "summary.db")
                .build().also { inst = it }
        }
    }
}
