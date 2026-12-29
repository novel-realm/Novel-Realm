package com.novelrealm.mobile.core.ui.attachment.novel

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentSheet
import com.novelrealm.mobile.core.ui.attachment.drawer.DrawerEmpty
import com.novelrealm.mobile.core.ui.attachment.drawer.DrawerSearch
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedNovel
import com.novelrealm.mobile.core.ui.novel.CoverFrame
import com.novelrealm.mobile.core.ui.novel.NovelCover

@Composable
internal fun NovelDrawer(state: NovelDrawerState, pick: (SelectedNovel) -> Unit, exit: NrSheetExit) {
    val search = state.search
    val field = DrawerSearch(stringResource(R.string.ui_attachment_novel_hint), search.query, search::update)

    AttachmentSheet(stringResource(R.string.ui_attachment_novel_title), field, exit) {
        val groups = search.rows

        when {
            search.failed -> NrPageError(stringResource(R.string.ui_attachment_novel_failed_message), search::retry)
            groups == null -> NrLoadingFooter()
            groups.recent.isEmpty() && groups.library.isEmpty() ->
                DrawerEmpty(stringResource(R.string.ui_attachment_novel_empty))
            else -> key(groups) { NovelList(groups, pick) }
        }
    }
}

@Composable
private fun NovelList(groups: NovelGroups, pick: (SelectedNovel) -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        if (groups.recent.isNotEmpty()) {
            item { NovelHeading(stringResource(R.string.ui_attachment_recent_header)) }
            items(groups.recent, key = { it.book.novelId }) { NovelRow(it, pick) }
        }

        if (!groups.searching && groups.library.isNotEmpty()) {
            item { NovelHeading(stringResource(R.string.common_library_title)) }
        }

        items(groups.library, key = { it.book.novelId }) { NovelRow(it, pick) }
    }
}

@Composable
private fun NovelHeading(title: String) {
    NrText(NrTextRole.Item, title, Modifier.semantics { heading() }
        .padding(start = NrSpace.xl, top = NrSpace.md, bottom = NrSpace.xs),
        NrTextOptions(MaterialTheme.colorScheme.primary))
}

@Composable
private fun NovelRow(row: NovelOption, pick: (SelectedNovel) -> Unit) {
    val label = stringResource(R.string.ui_attachment_novel_description)

    Row(Modifier.fillMaxWidth().clickable(onClickLabel = label) { pick(row.book) }
        .padding(horizontal = NrSpace.xl, vertical = NrSpace.sm),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.lg), verticalAlignment = Alignment.CenterVertically) {
        NovelCover(row.artwork, null, Modifier.width(NrSize.touch - NrSpace.xs), CoverFrame(COVER_RATIO, NrShape.tiny))
        Column {
            NrText(NrTextRole.Body, row.book.title,
                options = NrTextOptions(maxLines = 2, overflow = TextOverflow.Ellipsis))
            row.book.author?.let { author ->
                NrText(NrTextRole.Secondary, author, options = NrTextOptions(MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis))
            }
        }
    }
}

private const val COVER_RATIO = 44f / 64f
