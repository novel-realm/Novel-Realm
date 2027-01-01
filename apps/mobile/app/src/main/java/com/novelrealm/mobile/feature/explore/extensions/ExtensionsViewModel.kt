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
// Modified for Novel Realm: a site is added at once, with no download, install step or update, and removed at once,
// from its details or a long press; the search filters a list of a few dozen sites at each key, without Mihon's
// delay; a failed refresh shows a toast.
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val REFRESH_FAILED = UiText.Resource(R.string.explore_extensions_refresh_failed_message)

/** The Extensions tab of Explorer: the sites of the index, which the member adds at once. */
class ExtensionsViewModel(private val extensionListRepository: ExtensionListRepository) : ViewModel() {
    private val query = MutableStateFlow<String?>(null)
    private val refreshing = MutableStateFlow(false)
    private val notices = MutableStateFlow<List<NrNotice>>(emptyList())

    val uiState: StateFlow<ExtensionsUiState> =
        combine(query, refreshing, notices, extensionListRepository.extensions) { search, busy, shown, extensions ->
            ExtensionsUiState(isLoading = false, isRefreshing = busy, searchQuery = search,
                items = extensionItems(extensions, search), notices = shown)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ExtensionsUiState())

    init {
        refresh()
    }

    fun onAction(action: ExtensionsAction) {
        when (action) {
            is ExtensionsAction.Search -> query.value = action.query
            is ExtensionsAction.Add -> extensionListRepository.add(action.key)
            is ExtensionsAction.Remove -> viewModelScope.launch { extensionListRepository.remove(action.key) }
            ExtensionsAction.Refresh -> refresh()
            is ExtensionsAction.NoticeShown -> notices.update { shown -> shown.filterNot { it.id == action.id } }
        }
    }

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
