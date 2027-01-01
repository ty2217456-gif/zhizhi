package com.zhizhi.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

data class PurposeSummary(
    val purpose: String,
    val totalDurationMs: Long,
    val count: Int
)

@Dao
interface WatchSessionDao {
    @Insert
    suspend fun insert(session: WatchSession): Long

    @Query("SELECT * FROM watch_sessions WHERE dateKey = :dateKey ORDER BY startTimeMs DESC")
    suspend fun getByDate(dateKey: String): List<WatchSession>

    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM watch_sessions WHERE dateKey = :dateKey")
    suspend fun getTotalDurationByDate(dateKey: String): Long

    @Query("SELECT COUNT(*) FROM watch_sessions WHERE dateKey = :dateKey")
    suspend fun getCountByDate(dateKey: String): Int

    @Query(
        """
        SELECT purpose, SUM(durationMs) AS totalDurationMs, COUNT(*) AS count
        FROM watch_sessions
        WHERE dateKey = :dateKey
        GROUP BY purpose
        ORDER BY totalDurationMs DESC
        """
    )
    suspend fun getPurposeSummaryByDate(dateKey: String): List<PurposeSummary>

    @Query("DELETE FROM watch_sessions WHERE dateKey = :dateKey")
    suspend fun deleteByDate(dateKey: String)
}
