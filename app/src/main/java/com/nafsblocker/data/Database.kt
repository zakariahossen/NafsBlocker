package com.nafsblocker.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

enum class BlockType { APP, WEBSITE, KEYWORD }

const val DAY_MS = 86_400_000L

@Entity(tableName = "blocked_items", indices = [Index(value = ["type", "value"], unique = true)])
data class BlockedItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: BlockType,
    val value: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "time_delay_requests")
data class TimeDelayRequest(
    @PrimaryKey val featureKey: String,
    val requestedAt: Long = System.currentTimeMillis(),
    val unlocksAt: Long = requestedAt + DAY_MS
)

@Dao
interface BlockedItemDao {
    @Query("SELECT * FROM blocked_items WHERE type = :type ORDER BY createdAt DESC")
    fun observe(type: BlockType): Flow<List<BlockedItem>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: BlockedItem)

    @Delete
    suspend fun delete(item: BlockedItem)
}

@Dao
interface TimeDelayDao {
    @Query("SELECT * FROM time_delay_requests ORDER BY unlocksAt")
    fun observeAll(): Flow<List<TimeDelayRequest>>

    // IGNORE keeps the original timer if a request already exists.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(request: TimeDelayRequest)

    @Query("DELETE FROM time_delay_requests WHERE featureKey = :key")
    suspend fun delete(key: String)
}

@Database(entities = [BlockedItem::class, TimeDelayRequest::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun blockedItems(): BlockedItemDao
    abstract fun timeDelays(): TimeDelayDao

    companion object {
        @Volatile private var instance: AppDatabase? = null
        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "nafs.db")
                .build().also { instance = it }
        }
    }
}
