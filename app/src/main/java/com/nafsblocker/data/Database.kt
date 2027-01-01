package com.nafsblocker.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

enum class BlockType { APP, WEBSITE, KEYWORD }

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
    val unlocksAt: Long = requestedAt + TimeDelayManager.DELAY_DURATION_MS
)

@Dao
interface BlockedItemDao {
    @Query("SELECT * FROM blocked_items WHERE type = :type ORDER BY createdAt DESC")
    fun observe(type: BlockType): Flow<List<BlockedItem>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: BlockedItem)

    @Query("SELECT * FROM blocked_items")
    fun observeAll(): Flow<List<BlockedItem>>

    @Query("DELETE FROM blocked_items WHERE id = :id")
    suspend fun deleteById(id: Long)


}

@Entity(tableName = "block_log")
data class BlockLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val matchedValue: String,
    val source: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface BlockLogDao {
    @Query("SELECT * FROM block_log ORDER BY id DESC LIMIT 10")
    fun observeRecent(): Flow<List<BlockLogEntity>>

    @Insert
    suspend fun insert(entry: BlockLogEntity)

    @Query("DELETE FROM block_log WHERE id NOT IN (SELECT id FROM block_log ORDER BY id DESC LIMIT 100)")
    suspend fun trim()

    @Query("DELETE FROM block_log")
    suspend fun clear()
}

@Dao
interface TimeDelayDao {
    @Query("SELECT * FROM time_delay_requests ORDER BY unlocksAt")
    fun observeAll(): Flow<List<TimeDelayRequest>>

    // IGNORE keeps the original timer if a request already exists.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(request: TimeDelayRequest)

    @Query("SELECT * FROM time_delay_requests WHERE featureKey = :key")
    suspend fun find(key: String): TimeDelayRequest?

    @Query("DELETE FROM time_delay_requests WHERE featureKey = :key")
    suspend fun delete(key: String)
}

@Database(entities = [BlockedItem::class, TimeDelayRequest::class, BlockLogEntity::class, AppTimeLimit::class, FocusModeSchedule::class], version = 4, exportSchema = false)
@TypeConverters(StringListConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun blockedItems(): BlockedItemDao
    abstract fun timeDelays(): TimeDelayDao
    abstract fun blockLog(): BlockLogDao
    abstract fun timeLimits(): AppTimeLimitDao
    abstract fun focusModes(): FocusModeDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL(
                "CREATE TABLE IF NOT EXISTS `block_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`type` TEXT NOT NULL, `matchedValue` TEXT NOT NULL, `source` TEXT NOT NULL, `timestamp` INTEGER NOT NULL)"
            )
        }
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL(
                "CREATE TABLE IF NOT EXISTS `app_time_limits` (`packageName` TEXT NOT NULL, `dailyLimitMinutes` INTEGER NOT NULL, " +
                    "`enabled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`packageName`))"
            )
        }
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL(
                "CREATE TABLE IF NOT EXISTS `focus_schedules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, `daysOfWeekMask` INTEGER NOT NULL, `startMinutes` INTEGER NOT NULL, " +
                    "`endMinutes` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `whitelistedPackages` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL)"
            )
        }
        @Volatile private var instance: AppDatabase? = null
        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "nafs.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build().also { instance = it }
        }
    }
}
