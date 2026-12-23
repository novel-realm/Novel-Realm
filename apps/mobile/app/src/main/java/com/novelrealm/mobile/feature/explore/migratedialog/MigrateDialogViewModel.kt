// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/mihon/feature/migration/dialog/MigrateMangaDialog.kt
// (MigrateDialogViewModel).
// Modified for Novel Realm: the novels are named by the route; which data apply is asked of the flags; a choice is
// kept as it is made; a move whose target list is incomplete or whose site fails leaves the dialog open with the
// reason.
package com.novelrealm.mobile.feature.explore.migratedialog

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.migration.migrate.MigrationNovels
import com.novelrealm.mobile.core.data.migration.settings.MigrationFlag
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Mihon's migration of one novel to another, both rows of the phone. */
class MigrateDialogViewModel(
    private val migrationNovels: MigrationNovels,
    private val preferences: SourcePreferences,
    saved: SavedStateHandle,
) : ViewModel() {
    private val route = saved.toRoute<MigrateDialogRoute>()
    private val state = MutableStateFlow(MigrateDialogUiState(selectedFlags = preferences.migrationFlags.get()))
    val uiState: StateFlow<MigrateDialogUiState> = state.asStateFlow()
    private var novels: Pair<Novel, Novel>? = null

    init {
        viewModelScope.launch {
            val current = migrationNovels.novel(route.fromNovelId) ?: return@launch
            val target = migrationNovels.novel(route.toNovelId) ?: return@launch

            novels = current to target
            state.update { it.copy(applicableFlags = MigrationFlag.entries.filter { flag -> flag.appliesTo(current) }) }
        }
    }

    fun onAction(action: MigrateDialogAction) {
        when (action) {
            is MigrateDialogAction.ToggleFlag -> {
                val selected = state.value.selectedFlags
                val flags = if (action.flag in selected) selected - action.flag else selected + action.flag

                preferences.migrationFlags.set(flags)
                state.update { it.copy(selectedFlags = flags) }
            }
            is MigrateDialogAction.Migrate -> migrate(action.copy)
        }
    }

    private fun migrate(copy: Boolean) {
        val (from, to) = novels?.takeUnless { state.value.isMigrating } ?: return

        state.update { it.copy(isMigrating = true, error = null) }
        viewModelScope.launch {
            // A tap outside closes the dialog and ends this scope: the novel must not stay moved by half.
            val error = withContext(NonCancellable) { migrationNovels.migrateNovel.move(from, to, copy) }

            state.update { it.copy(isMigrating = false, isMigrated = error == null, error = error) }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                MigrateDialogViewModel(container.migrations, container.sourcePreferences, createSavedStateHandle())
            }
        }
    }
}
