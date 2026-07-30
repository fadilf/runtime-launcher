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

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process

class UsageStatsRepository(context: Context) {
    private val applicationContext = context.applicationContext
    private val appOps = requireNotNull(
        applicationContext.getSystemService(AppOpsManager::class.java),
    )
    private val usageStatsManager =
        requireNotNull(applicationContext.getSystemService(UsageStatsManager::class.java))
    private val preferences =
        applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun isPermissionGranted(): Boolean =
        appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            applicationContext.packageName,
        ) == AppOpsManager.MODE_ALLOWED

    fun shouldPrompt(): Boolean =
        !isPermissionGranted() && !preferences.getBoolean(KEY_PROMPTED, false)

    fun markPrompted() {
        preferences.edit().putBoolean(KEY_PROMPTED, true).apply()
    }

    fun queryEvents(beginTime: Long, endTime: Long): UsageEvents? =
        usageStatsManager.queryEvents(beginTime, endTime)

    companion object {
        private const val PREFERENCES_NAME = "usage_predictions"
        private const val KEY_PROMPTED = "usage_access_prompted"
    }
}
