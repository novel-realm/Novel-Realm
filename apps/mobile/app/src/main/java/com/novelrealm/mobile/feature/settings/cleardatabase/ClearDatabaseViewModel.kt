// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/more/settings/screen/advanced/
// ClearDatabaseScreen.kt (ClearDatabaseViewModel).
// Modified for Novel Realm: manga renamed novel; the choice to keep the novels started is a row of the screen; the
// rows with a change the sync has yet to push are kept; the removed readings are left to the daily clean-up.
package com.novelrealm.mobile.feature.settings.cleardatabase

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.sourcedb.GetSourcesWithNonLibraryNovel
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.di.appContainer
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Deletes the novels outside the library of the sources the member chooses. */
internal class ClearDatabaseViewModel(private val sources: GetSourcesWithNonLibraryNovel) : ViewModel() {

    private val state = MutableStateFlow(ClearDatabaseUiState())
    val uiState: StateFlow<ClearDatabaseUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            state.map { it.keepRead }.distinctUntilChanged().collectLatest { keep ->
                sources.subscribe(keep).collect { items ->
                    val ids = items.mapTo(HashSet()) { it.id }

                    state.update { current ->
                        if (current.keepRead != keep) return@update current

                        val selected = current.selection.intersect(ids)

                        current.copy(isLoading = false, items = items, selection = selected,
                            confirming = current.confirming && (current.clearing || selected.isNotEmpty()))
                    }
                }
            }
        }
    }

    fun onAction(action: ClearDatabaseAction) {
        when (action) {
            is ClearDatabaseAction.Toggle -> state.update { current ->
                val selection = current.selection

                current.copy(selection = if (action.sourceId in selection) selection - action.sourceId
                    else selection + action.sourceId)
            }
            ClearDatabaseAction.SelectAll ->
                state.update { current -> current.copy(selection = current.items.mapTo(HashSet()) { it.id }) }
            ClearDatabaseAction.InvertSelection -> state.update { current ->
                current.copy(selection = current.items.map { it.id }.filterNot { it in current.selection }.toSet())
            }
            is ClearDatabaseAction.SetKeepRead -> state.update {
                if (it.isLoading || it.keepRead == action.keep) it
                else it.copy(keepRead = action.keep, isLoading = true)
            }
            ClearDatabaseAction.ShowConfirmation -> state.update { it.copy(confirming = it.selection.isNotEmpty()) }
            ClearDatabaseAction.HideConfirmation -> state.update { it.copy(confirming = false) }
            ClearDatabaseAction.Clear -> clear()
            is ClearDatabaseAction.NoticeShown ->
                state.update { current -> current.copy(notices = current.notices.filterNot { it.id == action.id }) }
        }
    }

    private fun clear() {
        val current = state.value.takeUnless { it.clearing || it.isLoading || it.selection.isEmpty() } ?: return

        state.update { it.copy(clearing = true) }
        viewModelScope.launch {
            val count = sources.delete(current.selection.toList(), current.keepRead)

            val done = NrNotice(UUID.randomUUID().toString(),
                UiText.Plural(R.plurals.clear_database_done_message, count))

            state.update {
                it.copy(clearing = false, confirming = false, selection = emptySet(), notices = it.notices + done)
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { ClearDatabaseViewModel(appContainer().interactors.getSourcesWithNonLibraryNovel) }
        }
    }
}
