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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class UsagePredictionController(context: Context) {
    private val applicationContext = context.applicationContext
    private val repository = UsageStatsRepository(applicationContext)
    private val dao = UsageDatabase.getInstance(applicationContext).usageSessionDao()
    private val collector = UsageCollector(repository, dao)
    private val predictor = UsagePredictor(dao, applicationContext.packageName)
    private val refreshMutex = Mutex()

    fun isPermissionGranted(): Boolean = repository.isPermissionGranted()

    fun shouldPrompt(): Boolean = repository.shouldPrompt()

    fun markPrompted() = repository.markPrompted()

    suspend fun refresh(): Boolean = refreshMutex.withLock {
        if (!repository.isPermissionGranted()) {
            UsagePredictionStore.update(emptyMap())
            return@withLock false
        }

        val predictions = withContext(Dispatchers.IO) {
            collector.collectSinceLastSession()
            dao.pruneOlderThan(System.currentTimeMillis() - RETENTION_MS)
            predictor.computePredictions()
        }
        UsagePredictionStore.update(predictions)
        true
    }

    companion object {
        private const val RETENTION_MS = 90L * 24 * 60 * 60 * 1_000L
    }
}

object UsagePredictionStore {
    @Volatile
    private var predictions: Map<String, String> = emptyMap()

    @JvmStatic
    fun predictionFor(packageName: String): String? = predictions[packageName]

    internal fun update(updatedPredictions: Map<String, String>) {
        predictions = updatedPredictions.toMap()
    }
}
