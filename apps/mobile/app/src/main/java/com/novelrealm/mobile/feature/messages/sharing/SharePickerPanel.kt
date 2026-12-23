package com.novelrealm.mobile.feature.messages.sharing

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.field.NrSearchEvents
import com.novelrealm.mobile.core.designsystem.field.NrSearchField
import com.novelrealm.mobile.core.designsystem.field.rememberDraftFieldState
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyContent
import com.novelrealm.mobile.core.designsystem.row.ListGroupHeader
import com.novelrealm.mobile.core.designsystem.row.ThumbnailText
import com.novelrealm.mobile.core.designsystem.row.ThumbnailTextRow
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect

/** The picker of one kind of share, opened from the attachment sheet, to which its arrow goes back. */
@Composable
internal fun SharePickerPanel(kind: MessageKind, events: SharePickerEvents,
    viewModel: SharePickerViewModel = viewModel(key = "share-${kind.name}", factory = SharePickerViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val back = { if (state.book != null) viewModel.onAction(SharePickerAction.Book(null)) else events.onBack() }
    val choose: (ShareChoice) -> Unit = { row ->
        if (state.kind == MessageKind.CHAPTER && state.book == null && !row.direct) {
            viewModel.onAction(SharePickerAction.Book(row.book))
        } else viewModel.onAction(SharePickerAction.Pick(row))
    }

    SideEffect(kind) {
        if (state.kind != kind || state.rows.isEmpty()) viewModel.onAction(SharePickerAction.Kind(kind))
    }

    SideEffect(state.picked) {
        state.picked?.let { card ->
            viewModel.onAction(SharePickerAction.Picked)
            events.onPick(state.kind, card)
        }
    }

    val title = state.book?.title ?: stringResource(shareTitle(kind))
    NrSheet(NrSheetSpec(title, initiallyExpanded = true, allowPartial = false),
        events.onDismiss) {
        Row(Modifier.fillMaxWidth().padding(end = NrSpace.lg), verticalAlignment = Alignment.CenterVertically) {
            NrIconButton(NrIconButtonSpec(
                stringResource(com.novelrealm.mobile.R.string.common_back), Icons.AutoMirrored.Outlined.ArrowBack),
                back)
            ShareSearch(stringResource(searchLabel(kind, state.book)), state.query) {
                viewModel.onAction(SharePickerAction.Search(it))
            }
        }

        ShareList(state, choose, { viewModel.onAction(SharePickerAction.More) }) {
            viewModel.onAction(SharePickerAction.Retry)
        }
    }
}

private fun shareTitle(kind: MessageKind) = when (kind) {
    MessageKind.CHAPTER -> com.novelrealm.mobile.R.string.messages_share_chapter_title
    MessageKind.QUOTE -> com.novelrealm.mobile.R.string.messages_share_quote_title
    else -> com.novelrealm.mobile.R.string.messages_share_novel_title
}

private const val LIST_HEIGHT_CELLS = 4

internal fun searchLabel(kind: MessageKind, book: ShareBook?): Int = when {
    kind == MessageKind.QUOTE -> com.novelrealm.mobile.R.string.messages_share_search_quote
    book != null -> com.novelrealm.mobile.R.string.messages_share_search_chapter
    else -> com.novelrealm.mobile.R.string.messages_share_search_novel
}

/** Choosing a book or leaving it empties the query, and the field follows. */
@Composable
private fun ShareSearch(label: String, query: String, search: (String) -> Unit) {
    val field = rememberDraftFieldState(query)

    NrSearchField(field.value, NrSearchEvents(label, { field.edit(it)?.let(search) }), Modifier.fillMaxWidth())
}

@Composable
private fun ShareList(state: SharePickerUiState, choose: (ShareChoice) -> Unit, more: () -> Unit, retry: () -> Unit) {
    val list = rememberLazyListState()
    val recent = state.recent.takeIf { state.query.isBlank() && state.book == null }.orEmpty()
    val current = state.rows.indexOfFirst { it.current }
    val recentLabel = stringResource(if (state.kind == MessageKind.CHAPTER)
        com.novelrealm.mobile.R.string.messages_share_resume_header
        else com.novelrealm.mobile.R.string.messages_share_recent_header)

    LoadMoreEffect(list, more)
    LaunchedEffect(state.book, current) { if (current > 0) list.scrollToItem(current) }
    // A fixed height: the sheet does not follow its content when it grows after it has opened.
    Column(Modifier.fillMaxWidth().height(NrSize.gridMin * LIST_HEIGHT_CELLS)) {
        PickStatus(state, retry)
        LazyColumn(Modifier.fillMaxWidth().weight(1f), list) {
            recentItems(recent, recentLabel, choose)
            items(state.rows, key = { "row-${it.key}" }) {
                ShareRow(it, choose)
            }

            listStatus(state, recent.isEmpty(), retry)
        }
    }
}

/** What becomes of the row picked, over the rows wherever they are scrolled: its link under way, or why it failed. */
@Composable
private fun PickStatus(state: SharePickerUiState, retry: () -> Unit) {
    if (state.linking) return NrLoadingFooter()

    state.unlinked?.let { NrPageError(it.message.resolve(), retry) }
}

/** « Reprendre » or « Lus récemment » over the reader's latest novels, when there are some. */
private fun LazyListScope.recentItems(recent: List<ShareChoice>, label: String, choose: (ShareChoice) -> Unit) {
    if (recent.isEmpty()) return

    item(key = "recent") { ListGroupHeader(label) }
    items(recent, key = { "recent-${it.key}" }) { ShareRow(it, choose) }
}

/** The spinner while rows load, the failure and « Réessayer », or « Aucun résultat » when nothing at all is shown. */
private fun LazyListScope.listStatus(state: SharePickerUiState, noRecent: Boolean, retry: () -> Unit) {
    val error = state.error

    when {
        state.loading -> item(key = "loading") { NrLoadingFooter() }
        error != null -> item(key = "error") { NrPageError(error.resolve(), retry) }
        state.rows.isEmpty() && noRecent -> item(key = "empty") {
            EmptyContent(stringResource(com.novelrealm.mobile.R.string.messages_share_no_results),
                Modifier.padding(vertical = NrSpace.section))
        }
    }
}

@Composable
private fun ShareRow(row: ShareChoice, choose: (ShareChoice) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val highlight = if (row.current) Modifier.background(colors.primaryContainer) else Modifier

    ThumbnailTextRow(ThumbnailText(row.label.resolve(), row.detail.resolve()), highlight.clickable { choose(row) }) {
        Box(Modifier.width(NrSize.touch - NrSpace.sm).aspectRatio(NrLayout.coverRatio).clip(NrShape.tiny)
            .background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
            NrIcon(NrIconSpec(Icons.AutoMirrored.Outlined.MenuBook, null), Modifier.size(NrSize.iconMeta),
                tint = colors.onSurfaceVariant)
            row.cover?.let {
                AsyncImage(resolveImageUrl(it), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            }
        }
    }
}

internal data class SharePickerEvents(val onPick: (MessageKind, MessageShareResponse) -> Unit,
    val onBack: () -> Unit, val onDismiss: () -> Unit)
