package com.novelrealm.mobile.feature.reader.passage.thread

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.R
import androidx.compose.ui.unit.Dp
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.sheet.AdaptiveSheet
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.composer.ComposerPrompt
import com.novelrealm.mobile.core.ui.discussion.DiscussionError
import com.novelrealm.mobile.core.ui.discussion.MissingCommentNotice
import com.novelrealm.mobile.core.ui.noticequeue.removalNotices
import com.novelrealm.mobile.feature.reader.gif.picker.GifPickerPanel
import com.novelrealm.mobile.feature.reader.passage.composer.PassageComposerSection
import com.novelrealm.mobile.feature.reader.passage.composer.replyTitle
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialUiState
import com.novelrealm.mobile.feature.reader.passage.social.withPendingRemovals

private const val RESTING_HEIGHT = 0.65f
private const val ACCESSORY_HEIGHT = 0.34f

@Composable
internal fun PassageThreadSheet(uiState: PassageSocialUiState, onAction: (PassageSocialAction) -> Unit) {
    val close = { onAction(PassageSocialAction.CloseThread) }
    AdaptiveSheet(onDismissRequest = close) {
        BackHandler { onAction(uiState.backAction()) }
        ThreadSheetBody(uiState.withPendingRemovals(), onAction)
        GifPickerPanel(uiState.gifPickerOpen, { onAction(PassageSocialAction.AttachGif(it)) },
            { onAction(PassageSocialAction.CloseGifPicker) })
    }
}

@Composable
private fun ThreadSheetBody(uiState: PassageSocialUiState, onAction: (PassageSocialAction) -> Unit) {
    val title = stringResource(R.string.reader_passage_title)
    BoxWithConstraints(Modifier.fillMaxWidth().semantics { paneTitle = title }) {
        val frame = if (uiState.editing) Modifier.fillMaxHeight().statusBarsPadding()
            else Modifier.fillMaxHeight(RESTING_HEIGHT)
        val accessories = maxHeight * ACCESSORY_HEIGHT
        Column(Modifier.fillMaxWidth().then(frame)) {
            ThreadSheetHeader(uiState.threadCommentCount, quotable = uiState.moved == null, onAction)
            ThreadPassageNotice(uiState)

            if (uiState.commentMissing) MissingCommentNotice(Modifier.padding(horizontal = NrSpace.lg))

            ThreadCommentList(uiState, onAction, Modifier.weight(1f))
            ThreadFooter(uiState, onAction, accessories)
        }
    }
}

private fun PassageSocialUiState.backAction(): PassageSocialAction = when {
    gifPickerOpen -> PassageSocialAction.CloseGifPicker
    mentions.isOpen -> PassageSocialAction.DismissMentions
    editing -> PassageSocialAction.SetEditing(false)
    else -> PassageSocialAction.CloseThread
}

@Composable
private fun ThreadFooter(uiState: PassageSocialUiState, onAction: (PassageSocialAction) -> Unit, accessories: Dp) {
    Column {
        if (uiState.removals.isNotEmpty()) NrSnackbarHost(removalNotices(uiState.removals, null, {}) { id, undo ->
            onAction(PassageSocialAction.FinishRemoval(id, undo))
        })

        if (!uiState.threadLoadFailed) uiState.error?.let {
            DiscussionError(it.resolve(), Modifier.padding(horizontal = NrSpace.lg))
        }

        // The comments of a passage gone from the text are read only: a new one would have no paragraph to answer.
        if (uiState.isSending || uiState.moved != null) return@Column

        if (uiState.editing) PassageComposerSection(uiState, onAction, attachmentsHeight = accessories)
        else {
            val gifAttached = stringResource(R.string.reader_comment_gif_attachment_description)
            val kept = uiState.draft.ifBlank { uiState.attachedGif?.let { gifAttached }.orEmpty() }

            ComposerPrompt(kept, { onAction(PassageSocialAction.SetEditing(true)) },
                Modifier.padding(horizontal = NrSpace.lg, vertical = NrSpace.sm),
                answered = uiState.replyTo?.let { uiState.replyTitle(it) })
        }
    }
}
