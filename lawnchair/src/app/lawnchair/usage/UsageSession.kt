/*
 * Copyright 2026, Lawnchair
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package app.lawnchair.usage

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(
    tableName = "usage_sessions",
    indices = [Index(value = ["package_name", "start_time"], unique = true)],
)
data class UsageSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "start_time") val startTime: Long,
    @ColumnInfo(name = "end_time") val endTime: Long,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "hour_of_day") val hourOfDay: Int,
    @ColumnInfo(name = "day_of_week") val dayOfWeek: Int,
)

@Dao
interface UsageSessionDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(sessions: List<UsageSession>)

    @Query(
        """
        SELECT duration_ms FROM usage_sessions
        WHERE package_name = :packageName
        AND hour_of_day IN (:hours)
        AND day_of_week IN (:days)
        ORDER BY start_time DESC
        LIMIT 500
        """,
    )
    suspend fun getDurations(
        packageName: String,
        hours: List<Int>,
        days: List<Int>,
    ): List<Long>

    @Query(
        """
        SELECT duration_ms FROM usage_sessions
        WHERE package_name = :packageName
        AND hour_of_day IN (:hours)
        ORDER BY start_time DESC
        LIMIT 500
        """,
    )
    suspend fun getDurationsByHour(packageName: String, hours: List<Int>): List<Long>

    @Query(
        """
        SELECT duration_ms FROM usage_sessions
        WHERE package_name = :packageName
        ORDER BY start_time DESC
        LIMIT 500
        """,
    )
    suspend fun getAllDurations(packageName: String): List<Long>

    @Query("SELECT DISTINCT package_name FROM usage_sessions")
    suspend fun getAllPackageNames(): List<String>

    @Query("SELECT MAX(end_time) FROM usage_sessions")
    suspend fun getLatestEndTime(): Long?

    @Query(
        """
        SELECT * FROM usage_sessions
        WHERE package_name = :packageName
        ORDER BY start_time DESC
        LIMIT 1
        """,
    )
    suspend fun getLatestSession(packageName: String): UsageSession?

    @Query("DELETE FROM usage_sessions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM usage_sessions WHERE start_time < :cutoffTime")
    suspend fun pruneOlderThan(cutoffTime: Long)
}

@Database(
    entities = [UsageSession::class],
    version = 1,
    exportSchema = false,
)
abstract class UsageDatabase : RoomDatabase() {
    abstract fun usageSessionDao(): UsageSessionDao

    companion object {
        @Volatile
        private var instance: UsageDatabase? = null

        fun getInstance(context: Context): UsageDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    UsageDatabase::class.java,
                    "usage_predictions.db",
                ).build().also { instance = it }
            }
    }
}
