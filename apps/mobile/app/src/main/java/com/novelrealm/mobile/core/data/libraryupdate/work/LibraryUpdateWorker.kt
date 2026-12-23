// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/data/library/LibraryUpdateWorker.kt.
// Modified for Novel Realm: the WorkManager glue of doWork alone, built by a factory of the app's configuration; the
// run itself is the LibraryUpdateJob.
package com.novelrealm.mobile.core.data.libraryupdate.work

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.novelrealm.mobile.core.data.libraryupdate.notify.LibraryUpdateNotifier
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import kotlin.coroutines.cancellation.CancellationException

/** What the worker needs: the run, its notifier, the scheduler, the settings and whether Wi-Fi is there. */
class LibraryUpdateWorkerParts(
    val job: LibraryUpdateJob,
    val notifier: LibraryUpdateNotifier,
    val scheduler: LibraryUpdateScheduler,
    val preferences: LibraryPreferences,
    val onWifi: () -> Boolean,
)

/**
 * Mihon's library update in WorkManager: a scheduled run waits for Wi-Fi before Android 9 when the settings ask it,
 * and for a manual run to end; the run shows its progress in the foreground. A cancelled run counts as done.
 */
class LibraryUpdateWorker private constructor(
    context: Context,
    parameters: WorkerParameters,
    private val parts: LibraryUpdateWorkerParts,
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val periodic = WORK_NAME_AUTO in tags

        if (periodic && waits()) return Result.retry()

        runCatching { setForeground(getForegroundInfo()) }

        val category = inputData.getLong(KEY_CATEGORY, -1L).takeIf { it != -1L }
        val outcome = runCatching { parts.job.run(UpdateRequest(periodic, category, inputData.getString(KEY_PROFILE))) }

        parts.notifier.cancelProgress()

        return when (val failure = outcome.exceptionOrNull()) {
            null, is CancellationException -> Result.success()
            else -> {
                Log.e(LIBRARY_UPDATE_LOG_TAG, "The library update failed", failure)
                Result.failure()
            }
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = parts.notifier.foregroundInfo()

    private suspend fun waits(): Boolean {
        val wifiOnly = LibraryPreferences.DEVICE_ONLY_ON_WIFI in parts.preferences.autoUpdateDeviceRestrictions.get()
        val noWifi = Build.VERSION.SDK_INT < Build.VERSION_CODES.P && wifiOnly && !parts.onWifi()

        return noWifi || parts.scheduler.manualRunning()
    }

    class Factory(private val parts: () -> LibraryUpdateWorkerParts) : WorkerFactory() {
        override fun createWorker(appContext: Context, workerClassName: String,
            workerParameters: WorkerParameters): ListenableWorker? =

            if (workerClassName == LibraryUpdateWorker::class.java.name) {
                LibraryUpdateWorker(appContext, workerParameters, parts())
            } else {
                null
            }
    }
}
