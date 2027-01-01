package com.nafsblocker.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.util.Calendar

const val MAX_SCHEDULES = 3
const val FOCUS_PREFIX = "focus_mode_"
const val FOCUS_DELETE_PREFIX = "focus_mode_delete_"

@Entity(tableName = "focus_schedules")
data class FocusModeSchedule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val daysOfWeekMask: Int, // bit 0 = Monday
    val startMinutes: Int,
    val endMinutes: Int,
    val enabled: Boolean = true,
    val whitelistedPackages: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

class StringListConverter {
    @TypeConverter fun fromList(list: List<String>): String = list.joinToString(",")
    @TypeConverter fun toList(value: String): List<String> = value.split(',').filter { it.isNotEmpty() }
}

@Dao
interface FocusModeDao {
    @Query("SELECT * FROM focus_schedules ORDER BY createdAt") fun getAll(): Flow<List<FocusModeSchedule>>
    @Query("SELECT * FROM focus_schedules WHERE id = :id") suspend fun find(id: Long): FocusModeSchedule?
    @Query("SELECT COUNT(*) FROM focus_schedules") suspend fun count(): Int
    @Insert suspend fun insert(schedule: FocusModeSchedule)
    @Update suspend fun update(schedule: FocusModeSchedule)
    @Query("DELETE FROM focus_schedules WHERE id = :id") suspend fun delete(id: Long)

    @Transaction
    suspend fun addIfRoom(schedule: FocusModeSchedule) {
        if (count() < MAX_SCHEDULES) insert(schedule)
    }
}

private fun FocusModeSchedule.covers(day: Int, minute: Int): Boolean {
    fun on(d: Int) = daysOfWeekMask and (1 shl d) != 0
    return if (startMinutes < endMinutes) on(day) && minute >= startMinutes && minute < endMinutes
    else (on(day) && minute >= startMinutes) || (on((day + 6) % 7) && minute < endMinutes)
}

fun FocusModeSchedule.isActive(nowMs: Long): Boolean {
    val c = Calendar.getInstance().apply { timeInMillis = nowMs }
    return enabled && covers((c.get(Calendar.DAY_OF_WEEK) + 5) % 7, c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE))
}

fun isFocusModeActiveNow(schedules: List<FocusModeSchedule>, nowMs: Long) = schedules.any { it.isActive(nowMs) }

/** True if the edit would block less than before. */
fun loosens(old: FocusModeSchedule, new: FocusModeSchedule): Boolean =
    !old.whitelistedPackages.containsAll(new.whitelistedPackages) ||
        (0 until 7).any { d -> (0 until 1440).any { m -> old.covers(d, m) && !new.covers(d, m) } }
