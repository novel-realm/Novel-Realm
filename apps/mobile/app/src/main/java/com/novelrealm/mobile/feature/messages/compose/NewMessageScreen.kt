// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.messages.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarSize
import com.novelrealm.mobile.core.designsystem.field.NrInlineField
import com.novelrealm.mobile.core.designsystem.field.NrInlineFieldSpec
import com.novelrealm.mobile.core.designsystem.field.NrInlineKind
import com.novelrealm.mobile.core.designsystem.field.rememberDraftFieldState
import com.novelrealm.mobile.core.designsystem.frame.NrContentState
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.keyboard.FocusWhenResumed
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyContent
import com.novelrealm.mobile.core.designsystem.row.ListGroupHeader
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Opacity
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.opening.Opening
import com.novelrealm.mobile.core.ui.opening.ReportOpened
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect
import com.novelrealm.mobile.core.ui.paging.NextPageFooter
import com.novelrealm.mobile.feature.messages.chrome.aroundList
import com.novelrealm.mobile.feature.messages.chrome.NewSearchEffect
import com.novelrealm.mobile.feature.messages.chrome.messageFeedback

private val RowHeight = NrSocialGeometry.identityTile

@Composable
internal fun NewMessageScreen(navigation: NewMessageNavigation, modifier: Modifier = Modifier,
    viewModel: NewMessageViewModel = viewModel(factory = NewMessageViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val rows = remember(state) { state.rows() }
    val feedback = messageFeedback(false, state.error, rows.isNotEmpty()) {
        viewModel.onAction(NewMessageAction.Retry)
    }

    ReportOpened(Opening.NewMessage, ready = true)
    NrScreen(NrFrame.Detail(NrTopBarSpec(stringResource(R.string.messages_compose_new_title), navigation.onBack)),
        feedback.aroundList(), modifier) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            RecipientField(state.query) { viewModel.onAction(NewMessageAction.Search(it)) }
            NrContentState(feedback, PaddingValues()) { PickerList(state, rows, navigation, viewModel::onAction) }
        }
    }
}

/** « À : » and the field inline under the bar, on the page itself, ruled off from the list by a hairline. */
@Composable
private fun RecipientField(query: String, search: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyLarge
    val field = rememberDraftFieldState(query)
    val focus = remember { FocusRequester() }
    val recipientPrefix = stringResource(R.string.messages_compose_recipient_prefix)
    val recipientLabel = stringResource(R.string.messages_compose_recipient_label)
    val searchReader = stringResource(R.string.messages_compose_search_reader_hint)
    var focused by rememberSaveable { mutableStateOf(false) }

    FocusWhenResumed(focus, asked = !focused) { focused = true }

    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = NrSize.touch + NrSpace.xs).padding(horizontal = NrSpace.lg),
            horizontalArrangement = Arrangement.spacedBy(NrSpace.md), verticalAlignment = Alignment.CenterVertically) {
            NrText(NrTextRole.Inherit, recipientPrefix,
                options = NrTextOptions(color = colors.onSurfaceVariant, style = style))
            NrInlineField(field.value, { field.edit(it)?.let(search) },
                NrInlineFieldSpec(searchReader, NrInlineKind.Search),
                Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = recipientLabel })
        }

        NrDivider()
    }
}

@Composable
private fun PickerList(state: NewMessageUiState, rows: List<NewMessageRow>, nav: NewMessageNavigation,
    send: (NewMessageAction) -> Unit) {
    val list = rememberLazyListState()

    NewSearchEffect(state.found) { list.requestScrollToItem(0) }

    if (state.nextPage.canStart()) LoadMoreEffect(list, state.nextPage.cursor) { send(NewMessageAction.More) }

    LazyColumn(Modifier.fillMaxSize(), list) {
        items(rows, key = { it.key }) { row -> PickerRow(row, nav) }

        if (state.nextPage.showFooter) item(key = "more") {
            NextPageFooter(state.nextPage, { send(NewMessageAction.RetryMore) })
        } else {
            pickerStatus(state, rows.isEmpty())
        }
    }
}

@Composable
private fun PickerRow(row: NewMessageRow, nav: NewMessageNavigation) {
    when (row) {
        is NewMessageRow.Header -> ListGroupHeader(row.title.resolve())
        is NewMessageRow.Person -> CandidateRow(row) { nav.onOpen(row.conversationId, row.id) }
    }
}

/** The spinner while the first people load, or what to do when none is found. */
private fun LazyListScope.pickerStatus(state: NewMessageUiState, empty: Boolean) {
    if (state.loading && state.candidates.isEmpty()) item(key = "loading") { NrLoadingFooter() }

    if (!state.loading && empty && state.error == null) item(key = "empty") {
        val message = stringResource(if (state.query.isBlank()) R.string.messages_compose_search_reader_message
            else R.string.messages_compose_search_no_reader_message)

        EmptyContent(message, Modifier.fillParentMaxSize())
    }
}

/**
 * A person to write to, in a row of one height: the face, the name and one quiet line, the relation or where the
 * message would go. One who no longer accepts messages stays visible, faded and inert.
 */
@Composable
private fun CandidateRow(row: NewMessageRow.Person, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val unavailable = stringResource(R.string.messages_compose_unavailable_state)
    val writeTo = stringResource(R.string.messages_compose_write_to_description, row.pseudo)
    val inert = Modifier.alpha(Opacity.disabledInk).semantics { stateDescription = unavailable }

    Row(Modifier.fillMaxWidth().clickable(enabled = row.enabled, onClickLabel = writeTo,
        onClick = open).then(if (row.enabled) Modifier else inert).heightIn(min = RowHeight)
        .padding(horizontal = NrSpace.lg, vertical = NrSpace.sm).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(NrSpace.md), verticalAlignment = Alignment.CenterVertically) {
        UserAvatar(AvatarIdentity(row.id, row.pseudo, row.avatarUrl), NrAvatarSize.list)

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(NrSpace.hair)) {
            NrText(NrTextRole.Body, row.pseudo,
                options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Medium))
            row.line?.let { CandidateLine(it, row.toRequests, colors.onSurfaceVariant) }
        }
    }
}

@Composable
private fun CandidateLine(text: com.novelrealm.mobile.core.designsystem.text.UiText, toRequests: Boolean, ink: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.xs + NrSpace.hair / 2),
        verticalAlignment = Alignment.CenterVertically) {
        if (toRequests) NrIcon(NrIconSpec(Icons.Outlined.Inbox, null), Modifier.size(NrSize.iconMeta - NrSpace.hair),
            tint = ink)
        NrText(NrTextRole.Meta, text.resolve(),
            options = NrTextOptions(color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis))
    }
}
