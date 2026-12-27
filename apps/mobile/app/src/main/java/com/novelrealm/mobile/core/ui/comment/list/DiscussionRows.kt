package com.novelrealm.mobile.core.ui.comment.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.ui.comment.discussion.CommentOrder
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.comment.thread.AddressedComment
import com.novelrealm.mobile.core.ui.comment.thread.CommentThread
import com.novelrealm.mobile.core.ui.comment.thread.CommentThreadActions
import com.novelrealm.mobile.core.ui.comment.thread.CommentThreadStyle
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.comment.thread.containsComment
import com.novelrealm.mobile.core.ui.discussion.CommentArrivals
import com.novelrealm.mobile.core.ui.discussion.MissingCommentNotice
import com.novelrealm.mobile.core.ui.discussion.rememberHighlighted
import kotlinx.coroutines.flow.collectLatest


internal class DiscussionRows(
    val state: DiscussionUiState,
    val shown: List<ThreadComment>,
    val send: (DiscussionAction) -> Unit,
    val actions: CommentThreadActions,
) {
    val hasContent: Boolean get() = state.error == null && (shown.isNotEmpty() || state.arrivals.isNotEmpty())
}

@Composable
internal fun ColumnScope.InlineRows(rows: DiscussionRows, style: CommentThreadStyle) {
    val highlight = rows.state.highlightedCommentId

    if (!rows.hasContent) {
        DiscussionPlaceholder(rows, Modifier.fillMaxWidth().height(EmptyDiscussionHeight))
    } else {
        rows.shown.forEach { root ->
            key(root.id) {
                CommentThread(rememberHighlighted(root, highlight), rows.actions,
                    Modifier.threadReveal(root, highlight), style)
            }
        }
    }

    Pagination(rows, Modifier.align(Alignment.CenterHorizontally))
}

@Composable
internal fun ScrollingRows(
    rows: DiscussionRows,
    layout: DiscussionLayout.Viewport,
    modifier: Modifier = Modifier,
) {
    val list = layout.list ?: rememberLazyListState()
    val actions = rows.writingActions(list)
    val density = LocalDensity.current
    val inset = with(density) { layout.topInset.roundToPx() }
    val padding by remember(list, inset, density, rows.hasContent) {
        derivedStateOf {
            if (rows.hasContent) with(density) { list.layoutInfo.spaceBelow(inset).toDp() } else NrSpace.none
        }
    }

    rows.ScrollToTarget(layout, list, inset)

    Box(modifier.fillMaxWidth()) {
        LazyColumn(state = list, contentPadding = PaddingValues(bottom = padding)) {
            layout.header?.let { header ->
                item(key = "header") { header() }
                item(key = "heading") {
                    DiscussionHeading(rows.state, rows.send,
                        Modifier.padding(start = NrSpace.lg, end = NrSpace.xs, top = NrSpace.md))
                }
            }

            if (rows.state.commentMissing) item { MissingCommentNotice(Modifier.padding(horizontal = NrSpace.lg)) }

            if (rows.state.firstPage > 0) item(key = "previous") { Pagination(rows, previous = true) }
            discussionItems(rows, actions, layout.header?.let { list })
        }

        CommentArrivals(rows.state.arrivals.size, { rows.send(DiscussionAction.ShowArrivals) },
            Modifier.align(Alignment.TopCenter).padding(top = layout.topInset),
            below = rows.state.order == CommentOrder.Oldest)
    }
}

/** Even a short discussion can scroll up to meet the bar, without pushing the last row off the screen. */
private fun LazyListLayoutInfo.spaceBelow(inset: Int): Int {
    val heading = visibleItemsInfo.firstOrNull { it.key == "heading" }
    val last = visibleItemsInfo.lastOrNull()

    return if (heading == null || last == null || last.index != totalItemsCount - 1) 0
    else (viewportSize.height - inset - (last.offset + last.size - heading.offset)).coerceAtLeast(0)
}

@Composable
private fun DiscussionRows.ScrollToTarget(layout: DiscussionLayout.Viewport, list: LazyListState, inset: Int) {
    val addressed = state.addressedId?.takeIf { state.composerOpen }
    val focus = state.highlightedCommentId ?: addressed
    val rootIndex = focus?.let { id -> shown.indexOfFirst { it.containsComment(id) } } ?: -1
    val heading = layout.header != null
    val offset = itemsBeforeThreads(heading)
    val first = if (heading) 1 else 0
    val top = inset.takeIf { addressed == null }

    LaunchedEffect(state.commentMissing) {
        if (state.commentMissing) list.scrollToItem(first, -inset)
    }

    LaunchedEffect(focus, rootIndex) {
        if (rootIndex < 0) return@LaunchedEffect

        when {
            !list.shows(shown[rootIndex].id, top) -> list.scrollToItem(rootIndex + offset, -inset)
            heading && top != null && list.firstVisibleItemIndex == 0 -> list.scrollToItem(first, -inset)
        }
    }
}

private fun DiscussionRows.itemsBeforeThreads(heading: Boolean): Int =
    (if (heading) 2 else 0) + (if (state.firstPage > 0) 1 else 0) + (if (state.commentMissing) 1 else 0)

private fun LazyListState.shows(id: Long, top: Int?) =
    layoutInfo.visibleItemsInfo.any { it.key == id && (top == null || it.offset >= top) }

@Composable
private fun DiscussionRows.writingActions(list: LazyListState): CommentThreadActions {
    val id = state.addressedId?.takeIf { state.composerOpen } ?: return actions
    val target = remember(id) { AddressedComment(id, BringIntoViewRequester()) }

    LaunchedEffect(list, target) {
        snapshotFlow { list.layoutInfo.viewportEndOffset }.collectLatest {
            withFrameNanos { }
            target.requester.bringIntoView()
        }
    }

    return remember(actions, target) { actions.copy(writingTo = target) }
}

private fun LazyListScope.discussionItems(rows: DiscussionRows, actions: CommentThreadActions,
    headed: LazyListState?) {
    if (!rows.hasContent) {
        item {
            DiscussionPlaceholder(rows, placeholderHeight(headed), Modifier.padding(NrSpace.lg))
        }

        return
    }

    items(rows.shown, key = { it.id }) { root ->
        CommentThread(rememberHighlighted(root, rows.state.highlightedCommentId), actions)
    }

    if (!rows.state.endReached) item { Pagination(rows) }
}

@Composable
private fun Pagination(rows: DiscussionRows, modifier: Modifier = Modifier, previous: Boolean = false) {
    if (!previous && (rows.state.threads.isEmpty() || rows.state.endReached)) return

    val status = if (rows.state.isLoadingMore) NrButtonStatus.Loading else NrButtonStatus.Ready
    val label = if (previous) R.string.ui_comment_previous_label else R.string.reader_comment_more_label

    NrButton(NrButtonSpec(stringResource(label), NrButtonKind.Text, status),
        { rows.send(if (previous) DiscussionAction.LoadPrevious else DiscussionAction.LoadMore) }, modifier)
}
