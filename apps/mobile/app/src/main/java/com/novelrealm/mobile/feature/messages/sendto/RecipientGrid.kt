package com.novelrealm.mobile.feature.messages.sendto

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarSize
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyContent
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Opacity
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect
import com.novelrealm.mobile.core.ui.paging.NextPageFooter
import com.novelrealm.mobile.feature.messages.chrome.NewSearchEffect

/** How a face of the grid stands: picked, sent or left to wait at an earlier try, or refused at the last one. */
private enum class Mark { None, Picked, Sent, Waiting, Failed }

private val CELL = NrAvatarSize.card + NrSpace.xxl

/** The round faces of the sheet, Instagram's grid: a tap checks a person, a second one lets them go. */
@Composable
internal fun RecipientGrid(state: SendToUiState, onAction: (SendToAction) -> Unit, modifier: Modifier = Modifier,
    header: @Composable () -> Unit) {
    val rows = remember(state.query, state.recents, state.people, state.picked) { state.rows() }
    val grid = rememberLazyGridState()

    NewSearchEffect(state.found) { grid.requestScrollToItem(0) }

    if (state.nextPage.canStart()) LoadMoreEffect(grid, rows.size) { onAction(SendToAction.More) }

    LazyVerticalGrid(GridCells.Adaptive(CELL), modifier.fillMaxWidth(), grid,
        PaddingValues(horizontal = NrSpace.sm, vertical = NrSpace.sm),
        verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        item(key = "item", span = { GridItemSpan(maxLineSpan) }) { header() }

        items(rows, key = { it.id }) { person ->
            RecipientCell(person, state.mark(person)) { onAction(SendToAction.Toggle(person)) }
        }

        recipientFeedback(state, onAction)

        val emptyGrid = rows.isEmpty() && !state.loading && !state.nextPage.showFooter && state.error == null

        if (emptyGrid) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
            val empty = stringResource(
                if (state.query.isBlank()) com.novelrealm.mobile.R.string.messages_compose_search_reader_message
                else com.novelrealm.mobile.R.string.messages_compose_search_no_reader_message)
            EmptyContent(empty, Modifier.padding(vertical = NrSpace.section))
        }
    }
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

private fun SendToUiState.mark(person: Recipient): Mark = when {
    person.id !in pickedIds -> Mark.None
    deliveries[person.id]?.error != null -> Mark.Failed
    waiting(person) -> Mark.Waiting
    sent(person) -> Mark.Sent
    else -> Mark.Picked
}

/** One face and its name; a member out of reach stays in sight, greyed and inert, as in New message. */
@Composable
private fun RecipientCell(person: Recipient, mark: Mark, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val state = stringResource(when (mark) {
        Mark.None -> when {
            person.enabled -> com.novelrealm.mobile.R.string.messages_send_not_selected_state
            person.pending -> com.novelrealm.mobile.R.string.messages_compose_request_pending_state
            else -> com.novelrealm.mobile.R.string.messages_compose_cannot_receive_state
        }
        Mark.Picked -> com.novelrealm.mobile.R.string.messages_send_selected_state
        Mark.Sent -> com.novelrealm.mobile.R.string.messages_status_sent
        Mark.Waiting -> com.novelrealm.mobile.R.string.messages_status_waiting
        Mark.Failed -> com.novelrealm.mobile.R.string.messages_send_failed_state
    })

    val inert = !person.enabled || mark == Mark.Sent || mark == Mark.Waiting

    Column(Modifier.clip(NrShape.medium).toggleable(mark != Mark.None, enabled = !inert, role = Role.Checkbox) {
        onToggle()
    }.alpha(if (person.enabled) 1f else Opacity.disabledInk).padding(vertical = NrSpace.xs)
        .semantics(mergeDescendants = true) {
            contentDescription = person.pseudo
            stateDescription = state
        }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
        Box(Modifier.clearAndSetSemantics {}) {
            UserAvatar(AvatarIdentity(person.id, person.pseudo, person.avatarUrl), NrAvatarSize.card)
            markIcon(mark)?.let { (icon, tint) ->
                NrIcon(NrIconSpec(icon, null), Modifier.align(Alignment.BottomEnd).size(NrSize.iconInline)
                    .background(colors.surfaceContainerHigh, NrShape.circle), tint = tint)
            }
        }

        NrText(NrTextRole.Meta, person.pseudo, Modifier.clearAndSetSemantics {},
            NrTextOptions(color = if (mark == Mark.Failed) colors.error
            else colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center))
    }
}

@Composable
@ReadOnlyComposable
private fun markIcon(mark: Mark): Pair<ImageVector, Color>? {
    val colors = MaterialTheme.colorScheme

    return when (mark) {
        Mark.None -> null
        Mark.Picked -> Icons.Filled.CheckCircle to colors.primary
        Mark.Sent -> Icons.Filled.CheckCircle to colors.onSurfaceVariant
        Mark.Waiting -> Icons.Filled.Schedule to colors.onSurfaceVariant
        Mark.Failed -> Icons.Filled.Error to colors.error
    }
}
