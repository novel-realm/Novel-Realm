// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, data/src/main/java/mihon/data/extension/repository/
// ExtensionStoreRepositoryImpl.kt.
// Modified for Novel Realm: a repository is known by the project that publishes it rather than by a signing key, so
// that a newer link to the same project replaces the one it had, and its list is a file of the phone.
package com.novelrealm.mobile.core.data.extension.repos

import com.novelrealm.mobile.core.data.extension.manager.ExtensionManager
import com.novelrealm.mobile.core.data.extension.manager.ExtensionTools
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** As Mihon's check of its extensions: a launch asks the repositories once a day at most. */
private val CHECK_INTERVAL_MILLIS = TimeUnit.DAYS.toMillis(1)

/** What came of a link the member gave. */
sealed interface RepositoryLink {
    /** The link answers with a list, which offers [extensions] extensions. */
    data class Found(val repository: ExtensionRepository, val extensions: Int, internal val list: String) :
        RepositoryLink

    /** What is written is no https address. */
    data object NotALink : RepositoryLink

    /** The address does not answer. */
    data object Unreachable : RepositoryLink

    /** The address answers with something no engine of the app reads. */
    data object NotAList : RepositoryLink
}

/** The repositories the member added, and what each of them lists. */
class RepositoryStore(
    private val tools: ExtensionTools,
    private val manager: ExtensionManager,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val files = tools.lists
    private val lock = Mutex()
    private val refreshLock = Mutex()
    private val state = MutableStateFlow<List<ExtensionRepository>?>(null)

    /** Null until the phone was read by [read]. */
    val repositories: StateFlow<List<ExtensionRepository>?> = state.asStateFlow()

    suspend fun read(): List<ExtensionRepository> = withContext(ioDispatcher) {
        lock.withLock { state.value ?: files.repositories().also { state.value = it } }
    }

    /** Reads the list at the address [text], without adding anything. */
    suspend fun find(text: String): RepositoryLink = withContext(ioDispatcher) {
        val link = text.trim().toHttpUrlOrNull()?.takeIf(HttpUrl::isHttps)

        try {
            if (link == null) RepositoryLink.NotALink else read(link, tools.downloads.text(link))
        } catch (_: IOException) {
            RepositoryLink.Unreachable
        }
    }

    private fun read(link: HttpUrl, list: String): RepositoryLink = tools.engines.firstNotNullOfOrNull { engine ->
        engine.read(list)?.let { RepositoryLink.Found(repositoryAt(link, engine.format), it.size, list) }
    } ?: RepositoryLink.NotAList

    /** Adds the repository [found], or moves the one of the same project to its new link. */
    suspend fun add(found: RepositoryLink.Found) = change(found.repository.key, found)

    /** Removes the repository [key]. Its extensions stay installed without a list to update them from. */
    suspend fun remove(key: String) = change(key, null)

    /** Asks every repository for its list again. Each failed refresh leaves the last list in place. */
    suspend fun refresh(): Boolean = askAll(onlyWhenDue = false).all { it }

    /** As [refresh], once a day at most. True when at least one new list was saved. */
    suspend fun refreshWhenDue(): Boolean = askAll(onlyWhenDue = true).any { it }

    private suspend fun askAll(onlyWhenDue: Boolean): List<Boolean> = withContext(ioDispatcher) {
        refreshLock.withLock {
            val all = read()
            val checked = files.checkedAt
            val recent = checked != null && clock() - checked in 0 until CHECK_INTERVAL_MILLIS

            if (all.isEmpty() || onlyWhenDue && recent) return@withLock emptyList()

            try {
                files.checkedAt = clock()
            } catch (_: IOException) {
                return@withLock listOf(false)
            }

            val answers = coroutineScope { all.map { async { it to newListOf(it) } }.awaitAll() }

            saveAnswers(answers)
        }
    }

    private suspend fun saveAnswers(answers: List<Pair<ExtensionRepository, String?>>): List<Boolean> {
        manager.installed()

        return lock.withLock {
            val current = state.value.orEmpty()

            // Even the same link may have been removed and added again while its old answer was on the way.
            val saved = answers.filter { (asked, _) -> current.any { it === asked } }.map { (repository, list) ->
                list != null && files.refreshList(repository, list)
            }

            if (saved.any { it }) manager.readLists(current)

            saved
        }
    }

    private suspend fun newListOf(repository: ExtensionRepository): String? =
        (find(repository.link) as? RepositoryLink.Found)?.takeIf { it.repository.format == repository.format }?.list

    private suspend fun change(key: String, found: RepositoryLink.Found?) {
        read()
        manager.installed()

        withContext(ioDispatcher) {
            lock.withLock {
                val changed = files.change(state.value.orEmpty(), key, found)

                state.value = changed
                manager.readLists(changed)
            }
        }
    }
}
