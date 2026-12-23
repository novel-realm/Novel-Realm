// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/migration/search/
// MigrateSearchScreen.kt.
// Modified for Novel Realm: the content of the global search of the app, without its filter of the sources; the header
// of a source opens nothing, where Mihon browses the source; a long press opens the page of a novel, as Mihon's. The
// screen draws the [MigrateSearchUiState] it is given.
package com.novelrealm.mobile.feature.explore.migratesearch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed
import com.novelrealm.mobile.feature.explore.globalsearch.GlobalSearchContent
import com.novelrealm.mobile.feature.explore.globalsearch.GlobalSearchNavigation

@Composable
fun MigrateSearchScreen(navigation: MigrateSearchNavigation, modifier: Modifier = Modifier,
    viewModel: MigrateSearchViewModel = viewModel(factory = MigrateSearchViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    MigrateSearchContent(state, viewModel::onAction, navigation, modifier)
}

@Composable
internal fun MigrateSearchContent(state: MigrateSearchUiState, onAction: (MigrateSearchAction) -> Unit,
    navigation: MigrateSearchNavigation, modifier: Modifier = Modifier) {
    val pick = { novel: Novel ->
        if (state.fromList) onAction(MigrateSearchAction.Pick(novel)) else navigation.onMigrate(novel.id)
    }

    val search = GlobalSearchNavigation(navigation.onBack, onOpenNovel = pick, onOpenSource = { _, _ -> },
        onHoldNovel = { novel -> navigation.onOpenSourceNovel(novel.id) })

    MoveWhenResumed(state.picked) { navigation.onBack() }

    GlobalSearchContent(state.search, search, { onAction(MigrateSearchAction.Search(it)) }, modifier)
}
