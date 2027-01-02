// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/extension/ExtensionManager.kt.
// Modified for Novel Realm: the extensions are files an engine runs rather than APKs Android installs, with no
// signature to trust, and an extension is updated from its own repository alone, which is half of its name.
package com.novelrealm.mobile.core.data.extension.manager

import com.novelrealm.mobile.core.data.extension.engine.ExtensionEngine
import com.novelrealm.mobile.core.data.extension.engine.ExtensionException
import com.novelrealm.mobile.core.data.extension.identity.FormerNames
import com.novelrealm.mobile.core.data.extension.identity.extensionName
import com.novelrealm.mobile.core.data.extension.repos.ExtensionRepository
import com.novelrealm.mobile.core.data.extension.repos.RepositoryFiles
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Where the extensions of the phone come from and what runs them, one engine per format. */
class ExtensionTools(
    val files: ExtensionFiles,
    val lists: RepositoryFiles,
    val downloads: ExtensionDownloads,
    val engines: List<ExtensionEngine>,
    val names: FormerNames = FormerNames(),
)

/**
 * Mihon's extension manager: the extensions the repositories list, those installed on the phone with their sources, and
 * the installation, the update and the removal of each. One that fails to load keeps its place with its failure, and
 * the others go on. Nothing is installed nor updated without the member.
 */
class ExtensionManager(
    private val tools: ExtensionTools,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
) {
    private val files = tools.files
    private val lists = tools.lists
    private val lock = Mutex()
    private val jobs = ConcurrentHashMap<String, Job>()

    private val listedState = MutableStateFlow(emptyList<ListedExtension>())
    private val loadedState = MutableStateFlow<List<LoadedExtension>?>(null)
    private val stepState = MutableStateFlow(emptyMap<String, InstallStep>())

    /** What the repositories list, from the last answer of each. */
    val listed: StateFlow<List<ListedExtension>> = listedState.asStateFlow()

    /** The extensions installed, null until the phone was read, the last list of each repository included. */
    val loaded: StateFlow<List<LoadedExtension>?> = loadedState.asStateFlow()

    /** The installations and the updates that run or failed, by the name of the extension. */
    val steps: StateFlow<Map<String, InstallStep>> = stepState.asStateFlow()

    /** The names of the extensions whose repository lists a newer version than the one installed. */
    val updates: Flow<Set<String>> =
        combine(listed, loaded.filterNotNull(), ::updatesOf).distinctUntilChanged()

    init {
        scope.launch(ioDispatcher) {
            // The lists come first: an extension known before them would look like one its repository dropped.
            readLists(lists.repositories())
            loadedState.value = files.installed().map(::load)
        }
    }

    /** The extensions installed, once the phone was read. */
    suspend fun installed(): List<LoadedExtension> = loaded.filterNotNull().first()

    /** Lists again what [repositories] offer, from the last answer kept of each. */
    fun readLists(repositories: List<ExtensionRepository>) {
        listedState.value = repositories.flatMap { repository ->
            val offers = lists.list(repository.key)?.let { engineOf(repository.format)?.read(it) }.orEmpty()

            offers.map { offer ->
                ListedExtension(tools.names.kept(extensionName(repository.key, offer.id)), repository.key, offer)
            }.distinctBy { it.name }
        }
    }

    /** Installs the extension [name] of a repository, or updates it to the version its repository lists. */
    fun install(name: String) {
        val item = listed.value.firstOrNull { it.name == name } ?: return
        val job = scope.launch(ioDispatcher, CoroutineStart.LAZY) { install(item) }

        if (jobs.putIfAbsent(name, job) != null) return job.cancel()

        stepState.update { it + (name to InstallStep.Pending) }

        job.invokeOnCompletion { cause ->
            if (cause is CancellationException) stepState.update { it - name }

            jobs.remove(name, job)
        }

        job.start()
    }

    /** Stops the installation or the update of [name]: the version installed stays. */
    fun cancel(name: String) {
        jobs[name]?.cancel() ?: stepState.update { it - name }
    }

    /**
     * Removes the extension [name] and all it kept, and stops its update if one runs. The novels read with it stay in
     * the library. A removal goes to its end, even when the screen that asked for it closes.
     */
    suspend fun uninstall(name: String) = withContext(ioDispatcher + NonCancellable) {
        installed()
        jobs[name]?.cancelAndJoin()

        lock.withLock {
            tools.engines.forEach { it.release(name) }
            files.remove(name)
            loadedState.update { all -> all.orEmpty().filter { it.extension.name != name } }
        }

        stepState.update { it - name }
    }

    private suspend fun install(item: ListedExtension) {
        try {
            installed()
            step(item, InstallStep.Downloading)

            val format = lists.repositories().firstOrNull { it.key == item.repository }?.format
            val engine = engineOf(format) ?: throw ExtensionException("No engine reads ${item.name}")
            val code = tools.downloads.text(item.offer.code)

            step(item, InstallStep.Installing)

            val facts = engine.open(item.offer, code)

            place(InstalledExtension(item.name, item.repository, engine.format, item.offer, "", facts), code)
            stepState.update { it - item.name }
        } catch (_: IOException) {
            step(item, InstallStep.Failed())
        } catch (error: ExtensionException) {
            step(item, InstallStep.Failed(error.message?.takeIf(String::isNotBlank) ?: error.rootMessage))
        }
    }

    // Under the lock, so that a removal and an update of one extension never leave half of each.
    private suspend fun place(extension: InstalledExtension, code: String) = lock.withLock {
        currentCoroutineContext().ensureActive()

        val kept = files.keep(extension, code)

        engineOf(extension.format)?.release(extension.name)
        loadedState.update { all -> all.orEmpty().filter { it.extension.name != kept.name } + load(kept) }
    }

    private fun load(extension: InstalledExtension): LoadedExtension {
        val sources = runCatching {
            val engine = engineOf(extension.format) ?: throw ExtensionException("No engine reads ${extension.format}")

            engine.sources(files.placeOf(extension))
        }

        return LoadedExtension(extension, sources.getOrDefault(emptyList()), sources.exceptionOrNull()?.rootMessage)
    }

    private fun step(item: ListedExtension, step: InstallStep) = stepState.update { it + (item.name to step) }

    private fun engineOf(format: String?): ExtensionEngine? = tools.engines.firstOrNull { it.format == format }
}

/** What went wrong first, in the words of the program that failed. */
private val Throwable.rootMessage: String
    get() = generateSequence(this) { it.cause }.last().let { it.message ?: it.toString() }
