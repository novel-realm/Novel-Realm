// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, sharedChapterItems of app/src/main/java/eu/kanade/presentation/manga/
// MangaScreen.kt.
// Modified for Novel Realm: a row is built only once on screen, from the selection and the day; the states of an empty
// list come from the novel page of main.
package com.novelrealm.mobile.feature.novel.chapters

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.spacing.NrNovelGeometry
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.date.LocalDay
import com.novelrealm.mobile.core.ui.date.relativeDayLabel
import java.time.Instant

/** The tag of the first chapter row, which the open measure of the debug build waits for. */
const val FIRST_CHAPTER_TAG = "novel-first-chapter"

/** Why a novel's list is empty, or whether the site is still listing it. */
enum class ChapterListPhase { READY, LISTING, FAILED }

/**
 * How the rows look: which are selected, what their swipes do, the current day of their dates, and whether they show
 * their download indicator, which a novel whose source is missing hides as Mihon's stub source.
 */
internal class ChapterRowLook(val selection: Set<Long>, val swipes: ChapterSwipes, val day: LocalDay,
    val downloadable: Boolean = true)

/**
 * What the chapter rows of a novel read: its list, the [phase] of its site list, the rows' look, and what a row and an
 * empty list do.
 */
internal class ChapterListContent(
    val novel: Novel,
    val list: NovelChapterList,
    val phase: ChapterListPhase,
    val look: ChapterRowLook,
    val actions: ChapterRowActions,
    val emptyActions: ChapterListEmptyActions,
)

/** What an empty list offers: the site again when it failed, the filters reset when they hide every chapter. */
internal class ChapterListEmptyActions(val onRetry: () -> Unit, val onResetFilters: () -> Unit)

internal fun LazyListScope.chapterItems(content: ChapterListContent) {
    if (content.list.items.isEmpty()) {
        item(key = "chapter-state", contentType = "chapter-state") { ChapterListMessage(content) }

        return
    }

    val first = content.list.items.first().key

    items(content.list.items, key = { it.key }, contentType = { it::class }) { item ->
        when (item) {
            is ChapterListItem.Item -> {
                val tag = if (item.key == first) Modifier.testTag(FIRST_CHAPTER_TAG) else Modifier

                ChapterRow(content.rowOf(item), content.actions, tag)
            }
            is ChapterListItem.MissingCount -> MissingChapterCountListItem(item.count)
        }
    }
}

@Composable
private fun ChapterListContent.rowOf(item: ChapterListItem.Item): ChapterRowUiState {
    val chapter = item.chapter
    val date = chapter.dateUpload ?: chapter.dateFetch
    val day = look.day
    val dateLabel = remember(date, day) { relativeDayLabel(Instant.ofEpochMilli(date.toEpochMilliseconds()), day) }
    val title = novel.chapterTitle(chapter).resolve()

    return ChapterRowUiState(chapter, title, dateLabel.resolve(), chapter.id in look.selection,
        look.selection.isNotEmpty(), look.swipes, item.downloadState, look.downloadable)
}

@Composable
private fun ChapterListMessage(content: ChapterListContent) {
    val list = content.list
    val box = Modifier.fillMaxWidth().height(NrNovelGeometry.chaptersPlaceholder)

    when {
        // As Mihon's page: while the site lists the chapters, only the refresh indicator at the top turns
        content.phase == ChapterListPhase.LISTING -> Unit
        content.phase == ChapterListPhase.FAILED && list.total == 0 ->
            EmptyScreen(stringResource(R.string.novel_chapters_unavailable_empty), box,
                actionLabel = stringResource(R.string.common_retry), onAction = content.emptyActions.onRetry)
        list.total == 0 -> EmptyScreen(stringResource(R.string.novel_chapters_empty), box)
        else -> EmptyScreen(stringResource(R.string.novel_chapters_no_matches_empty), box,
            actionLabel = stringResource(R.string.novel_reset_filters_label),
            onAction = content.emptyActions.onResetFilters)
    }
}
