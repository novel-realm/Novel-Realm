// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, MangaScreenSmallImpl and MangaScreenLargeImpl of
// app/src/main/java/eu/kanade/presentation/manga/MangaScreen.kt.
// Modified for Novel Realm: the body of the novel page of main, NovelPageBody, on the phone's rows.
package com.novelrealm.mobile.feature.novel.page

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import com.novelrealm.mobile.core.designsystem.scroll.VerticalFastScroller
import com.novelrealm.mobile.core.designsystem.spacing.NrNovelGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.ui.date.rememberLocalDay
import com.novelrealm.mobile.feature.novel.chapters.ChapterListContent
import com.novelrealm.mobile.feature.novel.chapters.ChapterListEmptyActions
import com.novelrealm.mobile.feature.novel.chapters.ChapterListHeader
import com.novelrealm.mobile.feature.novel.chapters.ChapterRowActions
import com.novelrealm.mobile.feature.novel.chapters.ChapterRowLook
import com.novelrealm.mobile.feature.novel.chapters.chapterItems
import com.novelrealm.mobile.feature.novel.header.InfoPlacement
import com.novelrealm.mobile.feature.novel.header.NovelActionFacts
import com.novelrealm.mobile.feature.novel.header.NovelActionRow
import com.novelrealm.mobile.feature.novel.header.NovelActionRowActions
import com.novelrealm.mobile.feature.novel.header.NovelDescription
import com.novelrealm.mobile.feature.novel.header.NovelDescriptionActions
import com.novelrealm.mobile.feature.novel.header.NovelInfoActions
import com.novelrealm.mobile.feature.novel.header.NovelInfoBox
import com.novelrealm.mobile.feature.novel.overview.NovelUiState

/** What both layouts of the page show, and what their rows and header do. */
internal class NovelBody(
    val state: NovelUiState,
    val list: LazyListState,
    val padding: PaddingValues,
    val header: NovelHeaderActions,
    val rows: NovelRowsActions,
)

/** What the header of the page does. */
internal class NovelHeaderActions(
    val info: NovelInfoActions,
    val row: NovelActionRowActions,
    val description: NovelDescriptionActions,
    val onChapterSettings: () -> Unit,
)

/** What the chapter rows and an empty list do. */
internal class NovelRowsActions(val row: ChapterRowActions, val empty: ChapterListEmptyActions)

/** Mihon's page: the header above the chapters on a phone, beside them on a tablet. */
@Composable
internal fun NovelPageBody(body: NovelBody, twoPanes: Boolean) {
    val direction = LocalLayoutDirection.current
    val edges = Modifier.fillMaxSize().padding(start = body.padding.calculateStartPadding(direction),
        end = body.padding.calculateEndPadding(direction))

    if (twoPanes) {
        BoxWithConstraints(edges) {
            NovelPanes(body, infoWidth = (maxWidth / 2).coerceAtMost(NrNovelGeometry.infoPaneLimit))
        }
    } else {
        Row(edges) { ChapterPane(body, embeddedHeader = true) }
    }
}

@Composable
private fun NovelPanes(body: NovelBody, infoWidth: Dp) {
    Row(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.width(infoWidth),
            contentPadding = PaddingValues(bottom = body.padding.calculateBottomPadding())) {
            novelInformation(body, body.padding.calculateTopPadding(), wide = true)
        }

        ChapterPane(body, embeddedHeader = false)
    }
}

@Composable
private fun RowScope.ChapterPane(body: NovelBody, embeddedHeader: Boolean) {
    val day = rememberLocalDay()
    val top = body.padding.calculateTopPadding()
    val state = body.state
    val novel = state.novel ?: return
    val downloadable = state.site?.stub != true
    val look = remember(state.selection, state.swipes, day, downloadable) {
        ChapterRowLook(state.selection, state.swipes, day, downloadable)
    }

    // The rows read only the novel's chapter settings: a header that changes, its details fetched, leaves them be.
    val content = remember(novel.id, novel.chapterFlags, state.list, state.refresh.phase, look, body.rows) {
        ChapterListContent(novel, state.list, state.refresh.phase, look, body.rows.row, body.rows.empty)
    }

    // The server's list, given whole, has its count at once; a list the site still gives page by page has none yet
    val growing = remember(state.refresh, state.list) {
        state.refresh.growing && state.list.chapters.none { it.provisional }
    }

    VerticalFastScroller(body.list, Modifier.weight(1f), topContentPadding = top) {
        LazyColumn(Modifier.fillMaxSize(), state = body.list, contentPadding = PaddingValues(
            top = if (embeddedHeader) NrSpace.none else top, bottom = body.padding.calculateBottomPadding())) {
            if (embeddedHeader) novelInformation(body, top, wide = false)

            item("chapter-header", contentType = "chapter-header") {
                ChapterListHeader(state.list.chapters.size.takeUnless { growing }, state.list.missingCount,
                    state.selection.isEmpty(), body.header.onChapterSettings)
            }

            if (state.listLoaded) chapterItems(content)
        }
    }
}

private fun LazyListScope.novelInformation(body: NovelBody, top: Dp, wide: Boolean) {
    val state = body.state
    val novel = state.novel ?: return
    val facts = NovelActionFacts(novel.favorite, novel.nextUpdate, novel.fetchInterval < 0, state.figures,
        state.site?.webUrl, state.reviews)

    item("novel-info", contentType = "novel-info") {
        NovelInfoBox(novel, state.site, InfoPlacement(top, wide), body.header.info)
    }

    item("novel-actions", contentType = "novel-actions") { NovelActionRow(facts, body.header.row) }
    item("novel-description", contentType = "novel-description") {
        NovelDescription(novel, initiallyExpanded = wide || state.fromSource, body.header.description)
    }
}
