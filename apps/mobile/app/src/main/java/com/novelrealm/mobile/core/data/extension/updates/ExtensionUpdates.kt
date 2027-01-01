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
// Modified for Novel Realm: its check of the updates and the end of their notification, apart from the manager.
package com.novelrealm.mobile.core.data.extension.updates

import com.novelrealm.mobile.core.data.extension.manager.ExtensionManager
import com.novelrealm.mobile.core.data.extension.repos.RepositoryStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Mihon's check of the extensions each time the app opens: the repositories are asked for their lists, and a
 * notification names the extensions to update, until none is left. The member alone updates them.
 */
class ExtensionUpdates(
    private val repositories: RepositoryStore,
    private val manager: ExtensionManager,
    private val notifier: ExtensionUpdateNotifier,
    private val scope: CoroutineScope,
) {
    private var opened = false

    /** Creates the channel, then takes the notification away once nothing is left to update. */
    fun start() {
        createChannel()

        scope.launch { manager.updates.filter { it.isEmpty() }.collect { notifier.dismiss() } }
    }

    fun createChannel() = notifier.createChannel()

    /**
     * The app opens on the screen, [restored] when Android brings back the one it had: in the same process, that is the
     * screen drawn again, and nothing is asked.
     */
    fun onOpen(restored: Boolean): Job? {
        if (restored && opened) return null

        opened = true

        return scope.launch { check() }
    }

    /** Silent when no repository answers. */
    private suspend fun check() {
        if (repositories.refresh().none { it }) return

        val waiting = manager.updates.first()
        val titles = manager.installed().map { it.extension }.filter { it.name in waiting }.map { it.offer.title }

        if (titles.isNotEmpty()) notifier.show(titles)
    }
}
