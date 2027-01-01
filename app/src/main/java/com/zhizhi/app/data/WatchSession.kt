package com.zhizhi.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "watch_sessions")
data class WatchSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val appPackage: String,
    val appName: String,
    val purpose: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationMs: Long,
    val dateKey: String // yyyy-MM-dd
)
