package com.novelrealm.mobile.feature.messages.sendto

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarMark
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarSize
import com.novelrealm.mobile.core.designsystem.field.NrSearchEvents
import com.novelrealm.mobile.core.designsystem.field.NrSearchField
import com.novelrealm.mobile.core.designsystem.field.rememberDraftFieldState
import com.novelrealm.mobile.core.designsystem.keyboard.NrFieldFocus
import com.novelrealm.mobile.core.designsystem.keyboard.NrSheetField
import com.novelrealm.mobile.core.designsystem.keyboard.nrFieldFocus
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.motion.nrGlideHeight
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyContent
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect
import com.novelrealm.mobile.core.ui.paging.NextPageFooter
import com.novelrealm.mobile.core.ui.sendto.Recipient
import com.novelrealm.mobile.core.ui.sendto.RecipientCell
import com.novelrealm.mobile.core.data.sendto.SendStart
import com.novelrealm.mobile.feature.messages.chrome.NewSearchEffect

private val CELL = NrAvatarSize.card + NrSpace.xxl

/** Whether the people take the room of the item: until someone is picked or while typing a search. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SendToUiState.searches(focus: NrFieldFocus): Boolean {
    // The end of the slide under way: the item leaves and comes back with the keyboard, not after it.
    val keyboard = WindowInsets.imeAnimationTarget.getBottom(LocalDensity.current) > 0
    val typing = focus.focused == NrSheetField.Search && keyboard

    return typing || picked.isEmpty() && (start == SendStart.Search || query.isNotBlank())
}

@Composable
internal fun RecipientGrid(state: SendToUiState, focus: NrFieldFocus,
    onAction: (SendToAction) -> Unit, header: @Composable () -> Unit) {
    val rows = remember(state.query, state.recents, state.people, state.picked, state.closed) { state.rows() }
    val grid = rememberLazyGridState()
    val searching = state.searches(focus)
    val motion = materialAppearance().motion
    val size = Modifier.fillMaxWidth().nrGlideHeight(searching)
    val preview = remember { MutableTransitionState(!searching) }.apply { targetState = !searching }
    // The people follow the edge of the preview as it folds, and glide to their new cells the rest of the time.
    val glide = motion.takeIf { preview.isIdle }

    NewSearchEffect(state.found to searching) { grid.requestScrollToItem(0) }

    if (state.nextPage.canStart()) LoadMoreEffect(grid, rows.size) { onAction(SendToAction.More) }

    LazyVerticalGrid(GridCells.Adaptive(CELL), if (searching) size.fillMaxHeight() else size, grid,
        PaddingValues(start = NrSpace.sm, end = NrSpace.sm, bottom = NrSpace.sm),
        verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        item(key = "item", span = { GridItemSpan(maxLineSpan) }) { FoldingItem(preview, motion, header) }

        item(key = "search", span = { GridItemSpan(maxLineSpan) }) {
            RecipientSearch(state.query, focus) { onAction(SendToAction.Search(it)) }
        }

        items(rows, key = { it.id }) { person ->
            Box(Modifier.animateItem(motion.effect(), glide?.resizeSpring(), motion.effect(Duration.fast)),
                propagateMinConstraints = true) {
                RecipientCell(person, state.mark(person)) { onAction(SendToAction.Toggle(person)) }
            }
        }

        recipientFeedback(state, onAction)

        val emptyGrid = rows.isEmpty() && !state.loading && !state.nextPage.showFooter && state.error == null

        if (emptyGrid) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
            val empty = stringResource(
                if (state.query.isBlank()) R.string.messages_compose_search_reader_message
                else R.string.messages_compose_search_no_reader_message)
            EmptyContent(empty, Modifier.padding(vertical = NrSpace.section))
        }
    }
}

/** The item to send, which the search field covers from its foot to give its room to the people, then uncovers. */
@Composable
private fun FoldingItem(shown: MutableTransitionState<Boolean>, motion: NrMotion, item: @Composable () -> Unit) {
    AnimatedVisibility(shown, Modifier.fillMaxWidth(),
        enter = expandVertically(motion.resizeSpring(), Alignment.Top) + fadeIn(motion.effect()),
        exit = shrinkVertically(motion.resizeSpring(), Alignment.Top) + fadeOut(motion.effect())) {
        Box(Modifier.padding(top = NrSpace.sm), propagateMinConstraints = true) { item() }
    }
}

@Composable
private fun RecipientSearch(query: String, focus: NrFieldFocus, search: (String) -> Unit) {
    val field = rememberDraftFieldState(query)

    NrSearchField(field.value, NrSearchEvents(
        stringResource(R.string.messages_mailbox_search_description),
        { field.edit(it)?.let(search) }),
        Modifier.fillMaxWidth().padding(horizontal = NrSpace.sm).nrFieldFocus(focus, NrSheetField.Search))
}

private fun LazyGridScope.recipientFeedback(state: SendToUiState, onAction: (SendToAction) -> Unit) {
    if (state.loading && state.people.isEmpty()) item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
        NrLoadingFooter()
    }

    if (state.nextPage.showFooter) item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
        NextPageFooter(state.nextPage, { onAction(SendToAction.RetryMore) })
    }

    state.error?.let { error ->
        item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
            NrPageError(error.resolve(), { onAction(SendToAction.Retry) })
        }
    }
}

private fun SendToUiState.mark(person: Recipient): NrAvatarMark = when {
    person.id !in pickedIds -> NrAvatarMark.None
    deliveries[person.id]?.error != null -> NrAvatarMark.Failed
    waiting(person) -> NrAvatarMark.Waiting
    sent(person) -> NrAvatarMark.Sent
    else -> NrAvatarMark.Picked
}
