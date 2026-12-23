// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/migration/manga/
// MigrateMangaViewModel.kt (State).
// Modified for Novel Realm: a novel is only what its row shows of it.
package com.novelrealm.mobile.feature.explore.migratenovels

import com.novelrealm.mobile.core.data.novel.NovelCover
import com.novelrealm.mobile.core.designsystem.text.UiText

/** A novel of the library the member may migrate. */
data class MigratableNovel(val id: Long, val title: String, val cover: NovelCover?)

data class MigrateNovelsUiState(
    val isLoading: Boolean = true,
    val sourceName: String = "",
    val novels: List<MigratableNovel> = emptyList(),
    val selection: Set<Long> = emptySet(),
    val error: UiText? = null,
) {
    val isEmpty: Boolean get() = novels.isEmpty()

    val selectionMode: Boolean get() = selection.isNotEmpty()
}
