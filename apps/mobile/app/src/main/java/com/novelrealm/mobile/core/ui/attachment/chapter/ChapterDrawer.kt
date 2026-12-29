package com.novelrealm.mobile.core.ui.attachment.chapter

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.scroll.VerticalFastScroller
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.spacing.NrNovelGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentRequest
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentSheet
import com.novelrealm.mobile.core.ui.attachment.drawer.DrawerEmpty
import com.novelrealm.mobile.core.ui.attachment.drawer.DrawerFilter
import com.novelrealm.mobile.core.ui.attachment.drawer.DrawerSearch
import com.novelrealm.mobile.core.ui.chapterfilter.ChapterTabs

@Composable
internal fun ChapterDrawer(state: ChapterDrawerState, request: AttachmentRequest.Chapters, exit: NrSheetExit) {
    var filters by rememberSaveable { mutableStateOf(false) }
    val search = state.search
    val filter = DrawerFilter(stringResource(R.string.ui_attachment_chapter_filter_description),
        state.settings.chaptersFiltered(false)) { filters = true }
    val field = DrawerSearch(stringResource(R.string.novel_chapter_search_hint), search.query, search::update, filter)

    AttachmentSheet(stringResource(R.string.common_chapter_label), field, exit) {
        ChapterRow(null, request.selected == null) { request.pick(null) }
        NrDivider()

        val matches = search.rows

        when {
            search.failed -> NrPageError(stringResource(R.string.ui_attachment_chapter_failed_message), search::retry)
            matches == null -> NrLoadingFooter()
            matches.size == 0 -> DrawerEmpty(stringResource(R.string.novel_chapters_no_matches_empty))
            else -> key(matches) { ChapterList(matches, request) }
        }
    }

    if (filters) ChapterTabs(state.settings, state::change, { filters = false })
}

@Composable
private fun ChapterList(rows: ChapterMatches, request: AttachmentRequest.Chapters) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = rows.opening)

    VerticalFastScroller(list, Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list) {
            items(rows.size, key = { rows[it].chapter.chapterId }) { index ->
                val row = rows[index]

                ChapterRow(row, row.chapter.chapterId == request.selected) { request.pick(row.chapter) }
            }
        }
    }
}

@Composable
private fun ChapterRow(row: ChapterOption?, chosen: Boolean, pick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val status = row?.let { stringResource(if (it.read) R.string.novel_chapter_read_state else
        R.string.common_unread_state) }
    val ink = if (chosen) colors.primary else colors.onSurface

    Row(Modifier.fillMaxWidth().heightIn(min = NrSize.touch).clickable(onClick = pick).semantics {
        selected = chosen
        status?.let { stateDescription = it }
    }.padding(horizontal = NrSpace.xl), horizontalArrangement = Arrangement.spacedBy(NrNovelGeometry.filterInset),
        verticalAlignment = Alignment.CenterVertically) {
        if (row?.read == false) NrIcon(NrIconSpec(Icons.Filled.Circle, null),
            Modifier.size(NrNovelGeometry.unreadDot), tint = colors.primary)

        NrText(NrTextRole.Body, row?.label?.resolve() ?: stringResource(R.string.ui_chapter_whole_novel_label),
            Modifier.weight(1f), NrTextOptions(ink, maxLines = 1, overflow = TextOverflow.Ellipsis))

        if (chosen) NrIcon(NrIconSpec(Icons.Outlined.Check, null), Modifier.size(NrSize.iconInline), tint = ink)
    }
}
