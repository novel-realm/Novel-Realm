package com.novelrealm.mobile.core.ui.comment.discussion

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerStyle
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerToggle
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.composer.ComposerBar
import com.novelrealm.mobile.core.ui.composer.ComposerBarActions
import com.novelrealm.mobile.core.ui.composer.ComposerBarContent
import com.novelrealm.mobile.core.ui.composer.ComposerPrompt
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette

internal data class DiscussionEvents(
    val palette: ReactionPalette,
    val onShowLikes: ((commentId: Long, count: Long) -> Unit)? = null,
    val send: (DiscussionAction) -> Unit,
)

@Composable
internal fun DiscussionPrompt(uiState: DiscussionUiState, events: DiscussionEvents, modifier: Modifier = Modifier) {
    if (uiState.isSending || uiState.input == null) return

    val gif = stringResource(R.string.reader_comment_gif_attachment_description)
    val kept = uiState.draft.ifBlank { uiState.attachedGif?.let { gif }.orEmpty() }
    val answered = if (uiState.target is ComposerTarget.Reply) uiState.displayTitle.resolve() else null
    ComposerPrompt(kept.takeUnless { uiState.nothingTyped || uiState.target is ComposerTarget.Edit },
        { events.send(DiscussionAction.OpenComposer) }, modifier, answered)
}

@Composable
internal fun ComposerInputRow(
    uiState: DiscussionUiState,
    events: DiscussionEvents,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val onAction = events.send
    val input = uiState.input ?: return
    val editing = uiState.target is ComposerTarget.Edit

    ComposerBar(
        content = ComposerBarContent(
            draft = uiState.draft,
            caret = uiState.caret,
            placeholder = composerPlaceholder(uiState.target).resolve(),
            author = AvatarIdentity(uiState.myUserId, uiState.myPseudo, uiState.myAvatarUrl),
            maxLength = input.limit,
            canSend = uiState.canSend,
            sending = uiState.isSending,
            editing = editing,
            sendLabel = if (editing) stringResource(R.string.common_save) else null,
            quickEmoji = !uiState.mentions.isOpen,
            palette = events.palette,
        ),
        actions = ComposerBarActions(
            onDraftChange = { draft, caret -> onAction(DiscussionAction.ChangeDraft(draft, caret)) },
            onSend = { onAction(DiscussionAction.Send) },
            onGif = { onAction(DiscussionAction.OpenGifPicker) }.takeIf { uiState.canAttachGif },
            accessory = {
                NrSpoilerToggle(uiState.spoiler, style = NrSpoilerStyle.Comment) {
                    onAction(DiscussionAction.ToggleSpoiler)
                }
            },
        ),
        focusRequester = focusRequester,
        modifier = modifier,
    )
}
