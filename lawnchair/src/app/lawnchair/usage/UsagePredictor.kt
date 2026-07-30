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

import java.util.Calendar

/**
 * Predicts the duration of a session started now using a contextual median.
 *
 * Fallback order:
 * current time bucket + weekday/weekend -> current time bucket -> all sessions.
 */
class UsagePredictor(
    private val dao: UsageSessionDao,
    private val launcherPackageName: String,
) {
    suspend fun computePredictions(): Map<String, String> {
        val calendar = Calendar.getInstance()
        val hours = hourBucket(calendar.get(Calendar.HOUR_OF_DAY))
        val days = dayBucket(calendar.get(Calendar.DAY_OF_WEEK))

        return buildMap {
            dao.getAllPackageNames()
                .filterNot { it == launcherPackageName }
                .forEach { packageName ->
                    predict(packageName, hours, days)?.let { durationMs ->
                        put(packageName, formatDuration(durationMs))
                    }
                }
        }
    }

    private suspend fun predict(
        packageName: String,
        hours: List<Int>,
        days: List<Int>,
    ): Long? {
        val contextual = dao.getDurations(packageName, hours, days)
        if (contextual.size >= MIN_SESSIONS) return median(contextual)

        val sameTime = dao.getDurationsByHour(packageName, hours)
        if (sameTime.size >= MIN_SESSIONS) return median(sameTime)

        val all = dao.getAllDurations(packageName)
        return if (all.size >= MIN_SESSIONS) median(all) else null
    }

    private fun median(values: List<Long>): Long {
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[middle - 1] + sorted[middle]) / 2
        } else {
            sorted[middle]
        }
    }

    companion object {
        private const val MIN_SESSIONS = 5

        fun hourBucket(hour: Int): List<Int> = when (hour) {
            in 0..5 -> (0..5).toList()
            in 6..8 -> (6..8).toList()
            in 9..11 -> (9..11).toList()
            in 12..16 -> (12..16).toList()
            in 17..20 -> (17..20).toList()
            else -> (21..23).toList()
        }

        fun dayBucket(dayOfWeek: Int): List<Int> =
            if (dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY) {
                listOf(Calendar.SATURDAY, Calendar.SUNDAY)
            } else {
                listOf(
                    Calendar.MONDAY,
                    Calendar.TUESDAY,
                    Calendar.WEDNESDAY,
                    Calendar.THURSDAY,
                    Calendar.FRIDAY,
                )
            }

        fun formatDuration(durationMs: Long): String {
            val totalMinutes = durationMs / 60_000
            if (totalMinutes < 60) {
                val rounded = ((totalMinutes + 2) / 5 * 5).coerceAtLeast(1)
                return "~${rounded}m"
            }

            val roundedMinutes = (totalMinutes + 7) / 15 * 15
            val hours = roundedMinutes / 60
            val minutes = roundedMinutes % 60
            return if (minutes == 0L) "~${hours}h" else "~${hours}h${minutes}m"
        }
    }
}
