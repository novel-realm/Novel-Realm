// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, the chapter settings of app/src/main/java/eu/kanade/tachiyomi/ui/manga/
// MangaViewModel.kt (setUnreadFilter to resetToDefaultSettings).
// Modified for Novel Realm: split out of the view model, as the plan's porting limits ask.
package com.novelrealm.mobile.feature.novel.chapterfilter

import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novelpage.ChapterMarkRepository
import com.novelrealm.mobile.core.preference.chapter.ChapterFlagChange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the dialog changes: a setting of the novel's list, the defaults, or the novel back to them. */
internal class ChapterSettingsActions(
    val onChange: (ChapterFlagChange) -> Unit,
    val onSetAsDefault: (applyToLibrary: Boolean) -> Unit,
    val onResetToDefault: () -> Unit,
    val onDismissRequest: () -> Unit,
)

/** Mihon's settings of a novel's chapter list, each one write of the novel's row that the list follows. */
internal class NovelChapterFilters(private val marks: ChapterMarkRepository, private val scope: CoroutineScope) {

    fun change(novel: Novel, change: ChapterFlagChange) {
        scope.launch { marks.setFlag(novel, change) }
    }

    fun setAsDefault(novel: Novel, applyToLibrary: Boolean, onSaved: () -> Unit) {
        scope.launch {
            withContext(NonCancellable) { marks.saveAsDefault(novel, applyToLibrary) }

            if (isActive) onSaved()
        }
    }

    fun resetToDefault(novel: Novel) {
        scope.launch { marks.resetToDefault(novel) }
    }
}
