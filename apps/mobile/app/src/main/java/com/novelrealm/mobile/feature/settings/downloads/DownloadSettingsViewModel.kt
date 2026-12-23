// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, the preferences read and written by app/src/main/java/eu/kanade/presentation/
// more/settings/screen/SettingsDownloadScreen.kt, with the downloaded-only mode and the queue summary of
// app/src/main/java/eu/kanade/tachiyomi/ui/more/MoreScreenModel.kt.
// Modified for Novel Realm: a view model over L1d's preferences rather than preferences read in the composable; the
// shelves are named by uuid, the default one by "0".
package com.novelrealm.mobile.feature.settings.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.download.work.DownloadQueueRepository
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn

class DownloadSettingsViewModel(
    downloadPreferences: DownloadPreferences,
    basePreferences: BasePreferences,
    categoryRepository: CategoryRepository,
    queueRepository: DownloadQueueRepository,
) : ViewModel() {

    private val switches = mapOf(
        DownloadSwitch.WIFI_ONLY to downloadPreferences.downloadOnlyOverWifi,
        DownloadSwitch.DOWNLOADED_ONLY to basePreferences.downloadedOnly,
        DownloadSwitch.REMOVE_AFTER_MARKED_READ to downloadPreferences.removeAfterMarkedAsRead,
        DownloadSwitch.REMOVE_BOOKMARKED to downloadPreferences.removeBookmarkedChapters,
        DownloadSwitch.DOWNLOAD_NEW to downloadPreferences.downloadNewChapters,
        DownloadSwitch.DOWNLOAD_NEW_UNREAD_ONLY to downloadPreferences.downloadNewUnreadChaptersOnly,
    )

    private val numbers = mapOf(
        DownloadNumber.PARALLEL_SOURCES to downloadPreferences.parallelSourceLimit,
        DownloadNumber.REMOVE_AFTER_READ_SLOTS to downloadPreferences.removeAfterReadSlots,
        DownloadNumber.DOWNLOAD_AHEAD to downloadPreferences.autoDownloadWhileReading,
    )

    private val shelves = mapOf(
        DownloadShelves.REMOVE_EXCLUDED to downloadPreferences.removeExcludeCategories,
        DownloadShelves.DOWNLOAD_NEW_INCLUDED to downloadPreferences.downloadNewChapterCategories,
        DownloadShelves.DOWNLOAD_NEW_EXCLUDED to downloadPreferences.downloadNewChapterCategoriesExclude,
    )

    val uiState: StateFlow<DownloadSettingsUiState> = combine(
        (switches.values + numbers.values + shelves.values).map { preference -> preference.changes().map { } }.merge(),
        categoryRepository.getAllAsFlow(),
        summaryOf(queueRepository),
    ) { _, categories, queue ->
        DownloadSettingsUiState(
            switches = switches.mapValues { it.value.get() },
            numbers = numbers.mapValues { it.value.get() },
            shelves = shelves.mapValues { it.value.get() },
            shelfOptions = categories.map(Category::toShelfOption),
            queue = queue,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DownloadSettingsUiState())

    fun onAction(action: DownloadSettingsAction) {
        when (action) {
            is DownloadSettingsAction.Toggle -> switches.getValue(action.setting).set(action.on)
            is DownloadSettingsAction.Choose -> numbers.getValue(action.setting).set(action.value)
            is DownloadSettingsAction.PickShelves -> shelves.getValue(action.setting).set(action.keys)
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                DownloadSettingsViewModel(container.downloadPreferences, container.basePreferences,
                    container.database.categoryRepository, container.downloads.queueRepository)
            }
        }
    }
}

/** The queue as Mihon's More screen sums it up: every chapter it holds, those in error too, and whether it runs. */
private fun summaryOf(queueRepository: DownloadQueueRepository): Flow<QueueSummary> =
    combine(queueRepository.queue, queueRepository.running) { queue, running ->
        QueueSummary(queue.size, paused = queue.isNotEmpty() && !running)
    }

private fun Category.toShelfOption() = ShelfOption(settingKey, if (isSystemCategory) null else name)
