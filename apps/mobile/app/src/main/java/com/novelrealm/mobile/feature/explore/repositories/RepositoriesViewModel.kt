// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 762f71d, app/src/main/java/eu/kanade/presentation/more/settings/screen/browse/
// ExtensionStoresViewModel.kt.
// Modified for Novel Realm: one entry for the screen's actions; closing the dialog gives up on a link still being
// read; a refresh one repository did not answer shows a toast, as that of the extensions does.
package com.novelrealm.mobile.feature.explore.repositories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.extension.repos.RepositoryLink
import com.novelrealm.mobile.core.data.extension.repos.RepositoryStore
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.explore.extensions.ExtensionRefresh
import com.novelrealm.mobile.feature.explore.repositoryedit.RefusedLink
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RepositoriesViewModel(private val repositoryStore: RepositoryStore) : ViewModel() {
    private val dialog = MutableStateFlow<RepositoryDialog?>(null)
    private val refresh = ExtensionRefresh(viewModelScope) { repositoryStore.refresh().all { it } }
    private var adding: Job? = null

    val uiState: StateFlow<RepositoriesUiState> =
        combine(repositoryStore.repositories.filterNotNull(), dialog, refresh.busy, refresh.notices) {
            all, open, busy, shown ->
            RepositoriesUiState(isLoading = false, isRefreshing = busy, repositories = all, dialog = open,
                notices = shown)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, RepositoriesUiState())

    init {
        viewModelScope.launch { repositoryStore.read() }
    }

    fun onAction(action: RepositoriesAction) {
        when (action) {
            is RepositoriesAction.ShowDialog -> show(action.dialog)
            RepositoriesAction.DismissDialog -> show(null)
            is RepositoriesAction.Add -> add(action.link)
            // The removal ends even when the page is left while it runs.
            is RepositoriesAction.Remove -> viewModelScope.launch {
                try {
                    withContext(NonCancellable) { repositoryStore.remove(action.key) }
                } catch (_: IOException) {
                    refresh.failed(UiText.Resource(R.string.explore_repository_storage_error))
                }
            }
            RepositoriesAction.Refresh -> refresh.start()
            is RepositoriesAction.NoticeShown -> refresh.shown(action.id)
        }
    }

    private fun show(next: RepositoryDialog?) {
        adding?.cancel()
        dialog.value = next
    }

    private fun add(link: String) {
        if (adding?.isActive == true) return

        dialog.update { (it as? RepositoryDialog.Add)?.copy(adding = true) }
        adding = viewModelScope.launch {
            when (val answer = repositoryStore.find(link)) {
                is RepositoryLink.Found -> try {
                    repositoryStore.add(answer)
                    dialog.value = null
                } catch (_: IOException) {
                    refuse(link, R.string.explore_repository_storage_error)
                }
                RepositoryLink.NotALink -> refuse(link, R.string.explore_repository_no_link_error)
                RepositoryLink.Unreachable -> refuse(link, R.string.explore_repository_no_answer_error)
                RepositoryLink.NotAList -> refuse(link, R.string.explore_repository_no_list_error)
            }
        }
    }

    private fun refuse(link: String, reason: Int) = dialog.update { open ->
        (open as? RepositoryDialog.Add)?.let {
            val attempt = (it.refused?.attempt ?: 0) + 1

            it.copy(adding = false, refused = RefusedLink(link, UiText.Resource(reason), attempt))
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { RepositoriesViewModel(appContainer().repositoryStore) }
        }
    }
}
