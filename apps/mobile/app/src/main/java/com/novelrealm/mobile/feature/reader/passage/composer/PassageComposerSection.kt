package com.novelrealm.mobile.feature.reader.passage.composer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerToggle
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.composer.AttachedGifPreview
import com.novelrealm.mobile.core.ui.composer.ComposerBar
import com.novelrealm.mobile.core.ui.composer.ComposerBarActions
import com.novelrealm.mobile.core.ui.composer.ComposerBarContent
import com.novelrealm.mobile.core.ui.composer.ComposerContextBar
import com.novelrealm.mobile.core.ui.composer.ComposerContextContent
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestions
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialUiState
import com.novelrealm.mobile.feature.reader.reaction.ReactionPalettePanel

@Composable
internal fun PassageComposerSection(uiState: PassageSocialUiState, onAction: (PassageSocialAction) -> Unit,
    attachmentsHeight: Dp, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    val reply = uiState.replyTo
    val placeholder = stringResource(if (reply == null) R.string.reader_passage_comment_hint
        else R.string.reader_passage_reply_hint)

    SideEffect(reply?.id, uiState.gifPickerOpen) { if (!uiState.gifPickerOpen) focus.requestFocus() }

    Column(modifier.padding(horizontal = NrSpace.md)) {
        Column(Modifier.heightIn(max = attachmentsHeight).verticalScroll(rememberScrollState())) {
            reply?.let {
                ComposerContextBar(ComposerContextContent(Icons.AutoMirrored.Filled.Reply,
                    uiState.replyTitle(it), it.replySnippet()),
                    { onAction(PassageSocialAction.CancelReply) })
            }

            uiState.attachedGif?.let { AttachedGifPreview(it, onRemove = { onAction(PassageSocialAction.RemoveGif) }) }
            MentionSuggestions(uiState.mentions, { onAction(PassageSocialAction.PickMention(it)) },
                { onAction(PassageSocialAction.DismissMentions) })
        }

        ReactionPalettePanel(content = { palette ->
            ComposerBar(
                ComposerBarContent(uiState.draft,
                    placeholder,
                    AvatarIdentity(uiState.myUserId, uiState.myPseudo, uiState.myAvatarUrl),
                    PassageRepository.MAX_BODY_LENGTH,
                    canSend = uiState.canSend, sending = uiState.isSending, quickEmoji = !uiState.mentions.isOpen,
                    caret = uiState.caret, palette = palette),
                ComposerBarActions({ draft, caret -> onAction(PassageSocialAction.ChangeDraft(draft, caret)) },
                    { onAction(PassageSocialAction.Send) },
                    { onAction(PassageSocialAction.OpenGifPicker) }
                        .takeIf { uiState.gifAvailable && uiState.attachedGif == null },
                    accessory = { NrSpoilerToggle(uiState.spoiler) { onAction(PassageSocialAction.ToggleSpoiler) } }),
                focus,
            )
        })
    }
}

@Composable
@ReadOnlyComposable
internal fun PassageSocialUiState.replyTitle(answered: PassageCommentResponse): String = when {
    answeredGone -> stringResource(R.string.ui_comment_deleted_message)
    answered.pseudo == null || answered.authorDeleted -> stringResource(R.string.reader_passage_reply_default_label)
    else -> stringResource(R.string.reader_passage_reply_label, answered.pseudo)
}

private fun PassageCommentResponse.replySnippet(): String? = when {
    deleted || spoiler -> null
    body.isNotBlank() -> body
    gifUrl != null -> "GIF"
    else -> null
}
