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

import android.app.usage.UsageEvents
import java.util.Calendar

/**
 * Converts activity lifecycle events into logical app sessions.
 *
 * Short activity transitions from the same package are merged so navigation,
 * permission screens, and in-app activities do not become separate sessions.
 */
class UsageCollector(
    private val usageStatsRepository: UsageStatsRepository,
    private val dao: UsageSessionDao,
) {
    suspend fun collectSinceLastSession() {
        if (!usageStatsRepository.isPermissionGranted()) return

        val now = System.currentTimeMillis()
        val lastEnd = dao.getLatestEndTime()
        val beginTime = if (lastEnd == null) {
            now - BOOTSTRAP_WINDOW_MS
        } else {
            (lastEnd - OVERLAP_MS).coerceAtLeast(0)
        }
        collectRange(beginTime, now)
    }

    private suspend fun collectRange(beginTime: Long, endTime: Long) {
        val events = usageStatsRepository.queryEvents(beginTime, endTime) ?: return
        val sessions = mergeAdjacentSegments(parseEvents(events))
        if (sessions.isNotEmpty()) {
            dao.insertAll(mergeWithExistingSessions(sessions))
        }
    }

    private fun parseEvents(events: UsageEvents): List<UsageSession> {
        val resumedTimes = mutableMapOf<String, Long>()
        val segments = mutableListOf<UsageSession>()
        val event = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val packageName = event.packageName ?: continue
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> resumedTimes[packageName] = event.timeStamp
                UsageEvents.Event.ACTIVITY_PAUSED -> {
                    val startTime = resumedTimes.remove(packageName) ?: continue
                    createSession(packageName, startTime, event.timeStamp)?.let(segments::add)
                }
            }
        }
        return segments
    }

    private fun mergeAdjacentSegments(segments: List<UsageSession>): List<UsageSession> {
        val merged = mutableListOf<UsageSession>()
        for ((packageName, packageSegments) in segments.groupBy { it.packageName }) {
            val sorted = packageSegments.sortedBy { it.startTime }
            var currentStart = sorted.first().startTime
            var currentEnd = sorted.first().endTime

            for (segment in sorted.drop(1)) {
                if (segment.startTime - currentEnd <= MERGE_GAP_MS) {
                    currentEnd = maxOf(currentEnd, segment.endTime)
                } else {
                    createSession(packageName, currentStart, currentEnd)?.let(merged::add)
                    currentStart = segment.startTime
                    currentEnd = segment.endTime
                }
            }
            createSession(packageName, currentStart, currentEnd)?.let(merged::add)
        }
        return merged
    }

    private suspend fun mergeWithExistingSessions(
        sessions: List<UsageSession>,
    ): List<UsageSession> {
        val merged = mutableListOf<UsageSession>()
        for ((packageName, packageSessions) in sessions.groupBy { it.packageName }) {
            val sorted = packageSessions.sortedBy { it.startTime }
            val earliest = sorted.first()
            val existing = dao.getLatestSession(packageName)

            if (
                existing != null &&
                earliest.startTime - existing.endTime <= MERGE_GAP_MS
            ) {
                dao.deleteById(existing.id)
                createSession(
                    packageName,
                    minOf(existing.startTime, earliest.startTime),
                    maxOf(existing.endTime, earliest.endTime),
                )?.let(merged::add)
                merged.addAll(sorted.drop(1))
            } else {
                merged.addAll(sorted)
            }
        }
        return merged
    }

    private fun createSession(
        packageName: String,
        startTime: Long,
        endTime: Long,
    ): UsageSession? {
        val duration = endTime - startTime
        if (duration !in MIN_DURATION_MS..MAX_DURATION_MS) return null

        val calendar = Calendar.getInstance().apply { timeInMillis = startTime }
        return UsageSession(
            packageName = packageName,
            startTime = startTime,
            endTime = endTime,
            durationMs = duration,
            hourOfDay = calendar.get(Calendar.HOUR_OF_DAY),
            dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK),
        )
    }

    companion object {
        private const val MIN_DURATION_MS = 5_000L
        private const val MAX_DURATION_MS = 4 * 60 * 60 * 1_000L
        private const val MERGE_GAP_MS = 60_000L
        private const val OVERLAP_MS = 60_000L
        private const val BOOTSTRAP_WINDOW_MS = 7L * 24 * 60 * 60 * 1_000L
    }
}
