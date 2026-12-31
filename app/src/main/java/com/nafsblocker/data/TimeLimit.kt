package com.nafsblocker.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "app_time_limits")
data class AppTimeLimit(
    @PrimaryKey val packageName: String,
    val dailyLimitMinutes: Int,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface AppTimeLimitDao {
    @Query("SELECT * FROM app_time_limits ORDER BY createdAt")
    fun getAll(): Flow<List<AppTimeLimit>>

    @Query("SELECT * FROM app_time_limits WHERE packageName = :pkg")
    suspend fun find(pkg: String): AppTimeLimit?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(limit: AppTimeLimit)

    @Query("DELETE FROM app_time_limits WHERE packageName = :pkg")
    suspend fun delete(pkg: String)
}
