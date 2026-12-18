package com.example.fitnessapp.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface FitnessDao {

    @Query("SELECT * FROM fitness_profile WHERE id = 1")
    fun observeProfile(): Flow<FitnessProfileEntity?>

    @Query("SELECT * FROM stat_states")
    fun observeStats(): Flow<List<StatStateEntity>>

    @Query("SELECT * FROM activity_logs ORDER BY timestampMs DESC LIMIT 50")
    fun observeRecentLogs(): Flow<List<ActivityLogEntity>>

    @Query("SELECT * FROM activity_logs ORDER BY timestampMs ASC")
    suspend fun getAllLogsOnce(): List<ActivityLogEntity>

    @Query("SELECT * FROM fitness_profile WHERE id = 1")
    suspend fun getProfileOnce(): FitnessProfileEntity?

    @Query("SELECT * FROM stat_states")
    suspend fun getStatsOnce(): List<StatStateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: FitnessProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStats(stats: List<StatStateEntity>)

    @Insert
    suspend fun insertLog(log: ActivityLogEntity): Long

    @Insert
    suspend fun insertLogs(logs: List<ActivityLogEntity>)

    @Query("DELETE FROM activity_logs WHERE id = :id")
    suspend fun deleteLogById(id: Long)

    @Query("DELETE FROM activity_logs")
    suspend fun clearAllLogs()

    @Transaction
    suspend fun saveFullState(
        profile: FitnessProfileEntity,
        stats: List<StatStateEntity>,
        log: ActivityLogEntity? = null
    ): Long {
        upsertProfile(profile)
        upsertStats(stats)
        return if (log != null) insertLog(log) else -1L
    }

    @Transaction
    suspend fun restoreSnapshot(
        profile: FitnessProfileEntity,
        stats: List<StatStateEntity>,
        logIdToDelete: Long
    ) {
        upsertProfile(profile)
        upsertStats(stats)
        if (logIdToDelete >= 0L) {
            deleteLogById(logIdToDelete)
        }
    }

    @Transaction
    suspend fun resetAll(
        profile: FitnessProfileEntity,
        stats: List<StatStateEntity>
    ) {
        clearAllLogs()
        upsertProfile(profile)
        upsertStats(stats)
    }

    @Transaction
    suspend fun replaceAllWithLogs(
        profile: FitnessProfileEntity,
        stats: List<StatStateEntity>,
        logs: List<ActivityLogEntity>
    ) {
        clearAllLogs()
        upsertProfile(profile)
        upsertStats(stats)
        if (logs.isNotEmpty()) {
            insertLogs(logs)
        }
    }
}