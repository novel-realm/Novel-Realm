// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/extension/details/
// ExtensionDetailsViewModel.kt.
// Modified for Novel Realm: the extension is a site of the app or one of a repository, removed at once; its sources are
// shown or hidden as the filter of the Sources tab does; the cookies cleared are those of its address.
package com.novelrealm.mobile.feature.explore.extensiondetails

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.sitenetwork.SiteBrowsingStore
import com.novelrealm.mobile.core.data.source.extensions.ExtensionListRepository
import com.novelrealm.mobile.core.data.source.sources.SourceListRepository
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The details of an added extension: its sources to show or hide, its cookies, and its removal. */
class ExtensionDetailsViewModel(
    saved: SavedStateHandle,
    private val extensionListRepository: ExtensionListRepository,
    private val sourceListRepository: SourceListRepository,
    private val browsing: SiteBrowsingStore,
) : ViewModel() {
    private val key = saved.toRoute<ExtensionDetailsRoute>().key

    val uiState: StateFlow<ExtensionDetailsUiState> = combine(
        extensionListRepository.addedExtensions,
        extensionListRepository.extensions,
        sourceListRepository.sourcesOf(key),
    ) { added, extensions, sources ->
        detailsState(key in added, extensions.addedOne(key), sources)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ExtensionDetailsUiState())

    fun onAction(action: ExtensionDetailsAction) {
        when (action) {
            ExtensionDetailsAction.Remove -> viewModelScope.launch { extensionListRepository.remove(key) }
            is ExtensionDetailsAction.ToggleSource -> sourceListRepository.toggleHidden(action.sourceId)
            is ExtensionDetailsAction.SetAllSources ->
                sourceListRepository.setShown(uiState.value.sources.map { it.source.id }, action.enabled)
            ExtensionDetailsAction.ClearCookies -> clearSiteCookies()
        }
    }

    private fun clearSiteCookies() {
        val url = uiState.value.extension?.baseUrl ?: return

        browsing.clearCookies(url)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                ExtensionDetailsViewModel(createSavedStateHandle(), container.extensionListRepository,
                    container.sourceListRepository, container.siteBrowsingStore)
            }
        }
    }
}
