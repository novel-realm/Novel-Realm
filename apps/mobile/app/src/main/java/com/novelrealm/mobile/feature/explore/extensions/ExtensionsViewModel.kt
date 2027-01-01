// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/extension/
// ExtensionsViewModel.kt.
// Modified for Novel Realm: a site of the app is added at once, with no download, install step or update; an extension
// is removed at once, from its details or a long press; the search filters a list held in memory at each key, without
// Mihon's delay; a failed refresh shows a toast.
package com.novelrealm.mobile.feature.explore.extensions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.source.extensions.ExtensionListRepository
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.di.appContainer
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val REFRESH_FAILED = UiText.Resource(R.string.explore_extensions_refresh_failed_message)

/** The Extensions tab of Explorer: the sites of the app and the extensions of the repositories, hundreds of rows. */
class ExtensionsViewModel(private val extensionListRepository: ExtensionListRepository) : ViewModel() {
    private val query = MutableStateFlow<String?>(null)
    private val refreshing = MutableStateFlow(false)
    private val notices = MutableStateFlow<List<NrNotice>>(emptyList())

    // Off the main thread, apart from the text of the search, which its field has to show at once.
    private val rows = combine(extensionListRepository.extensions, extensionListRepository.steps, query) {
        extensions, steps, search ->
        ExtensionsUiState(isLoading = false, items = extensionItems(extensions, steps, search),
            updates = extensions.updates.size)
    }.flowOn(extensionListRepository.computation).stateIn(viewModelScope, SharingStarted.Eagerly, ExtensionsUiState())

    val uiState: StateFlow<ExtensionsUiState> = combine(query, refreshing, notices, rows) { search, busy, shown, list ->
        list.copy(isRefreshing = busy, searchQuery = search, notices = shown)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ExtensionsUiState())

    init {
        refresh()
    }

    fun onAction(action: ExtensionsAction) {
        when (action) {
            is ExtensionsAction.Search -> query.value = action.query
            is ExtensionsAction.Add -> extensionListRepository.add(action.key)
            is ExtensionsAction.Cancel -> extensionListRepository.cancel(action.key)
            ExtensionsAction.UpdateAll -> updateAll()
            is ExtensionsAction.Remove -> viewModelScope.launch { extensionListRepository.remove(action.key) }
            ExtensionsAction.Refresh -> refresh()
            is ExtensionsAction.NoticeShown -> notices.update { shown -> shown.filterNot { it.id == action.id } }
        }
    }

    private fun updateAll() = uiState.value.items.filterIsInstance<ExtensionListItem.Item>()
        .filter { it.group == ExtensionGroup.Updates }.forEach { extensionListRepository.add(it.extension.key) }

    private fun refresh() {
        if (refreshing.value) return

        refreshing.value = true
        viewModelScope.launch {
            val refreshed = extensionListRepository.refresh()

            if (!refreshed) notices.update { it + NrNotice(UUID.randomUUID().toString(), REFRESH_FAILED) }

            refreshing.value = false
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { ExtensionsViewModel(appContainer().extensionListRepository) }
        }
    }
}
