// Copyright 2015 Javier Tomás
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from keiyoushi/extensions-source at f8ef75b4, core/src/main/kotlin/keiyoushi/source/KeiSource.kt, its filter
// cache: readFilterCacheState, writeFilterCache and triggerBackgroundFilterFetch.
// Modified for Novel Realm: a class of its own, plain JSON in place of zstd, a scope passed in place of GlobalScope,
// and the data kept in memory once the file is read in that scope.
package com.novelrealm.mobile.core.data.source.theme

import com.novelrealm.mobile.core.sitenetwork.checks.Unattended
import com.novelrealm.mobile.core.sitenetwork.sites.BrowserCheckException
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

private const val MAX_FAILED_FETCHES = 3
private val FRESH_FOR = 3.days

/**
 * The data a source builds its filters from, such as the genres of its site, kept in [file] between two launches and
 * in memory while the app runs: the file is read once in [scope], so that [read], which the screens call on the main
 * thread, never touches the disk. The data is fetched again in [scope] when older than three days, and no more after
 * three failures in a row, until the next launch. A refused browser check leaves that count unchanged.
 */
class FilterDataCache(
    private val file: File,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private enum class Outcome { READY, CHECK_REQUIRED, FAILED }

    private class Refresh(val unattended: Boolean, val result: Deferred<Outcome>)

    private var fetching: Refresh? = null
    private val failures = AtomicInteger(0)
    private val stored = AtomicReference<Stored?>(null)
    private val loading: Job = scope.launch { stored.compareAndSet(null, readFile()) }

    /** The data kept, and whether it is younger than three days. */
    data class Kept(val data: JsonElement, val fresh: Boolean)

    /** The data kept and when it was saved, in milliseconds since the epoch. */
    private class Stored(val data: JsonElement, val savedAt: Long)

    /** The data in memory, null until the file is read or when there is none. */
    fun read(): Kept? =
        stored.get()?.let { Kept(it.data, fresh = clock() - it.savedAt <= FRESH_FOR.inWholeMilliseconds) }

    /**
     * Only the check policy follows the caller into the app scope. A visit during a silent search can use its
     * result, but if the site still requires a check the visit gets one chance to ask the member.
     */
    suspend fun refresh(force: Boolean = false, fetch: suspend () -> JsonElement): Job? {
        val unattended = currentCoroutineContext()[Unattended.Key]

        return synchronized(this) {
            val running = fetching?.takeIf { it.result.isActive }
            val visitDuringSearch = running?.unattended == true && unattended == null

            if (failures.get() >= MAX_FAILED_FETCHES || running != null && !visitDuringSearch) return null

            val result = scope.async(unattended ?: EmptyCoroutineContext) {
                when (val previous = running?.result?.await()) {
                    null, Outcome.CHECK_REQUIRED -> refreshAfterLoading(force, fetch)
                    else -> previous
                }
            }

            fetching = Refresh(unattended != null, result)
            result
        }
    }

    private suspend fun refreshAfterLoading(force: Boolean, fetch: suspend () -> JsonElement): Outcome {
        loading.join()

        if (!force && read()?.fresh == true) return Outcome.READY

        val result = fetched(fetch)

        when (result) {
            Outcome.READY -> failures.set(0)
            Outcome.FAILED -> failures.incrementAndGet()
            Outcome.CHECK_REQUIRED -> Unit
        }

        return result
    }

    private fun readFile(): Stored? = try {
        file.takeIf { it.isFile }?.let { Stored(Json.parseToJsonElement(it.readText()), it.lastModified()) }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    // A source that fails to read its site must not bring the app down: its filters stay those it has without data.
    private suspend fun fetched(fetch: suspend () -> JsonElement): Outcome = try {
        write(fetch())
        Outcome.READY
    } catch (_: BrowserCheckException) {
        Outcome.CHECK_REQUIRED
    } catch (_: IOException) {
        Outcome.FAILED
    } catch (_: IllegalArgumentException) {
        Outcome.FAILED
    } catch (_: IllegalStateException) {
        Outcome.FAILED
    }

    private fun write(data: JsonElement) {
        val parent = checkNotNull(file.absoluteFile.parentFile)

        parent.mkdirs()

        val temporary = File.createTempFile(file.name, ".part", parent)

        try {
            temporary.writeText(Json.encodeToString(JsonElement.serializer(), data))
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temporary.delete()
        }

        stored.set(Stored(data, file.lastModified()))
    }
}
