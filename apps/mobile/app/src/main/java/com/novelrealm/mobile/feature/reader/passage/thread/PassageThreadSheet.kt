package com.novelrealm.mobile.feature.reader.passage.thread

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.sheet.AdaptiveSheet
import com.novelrealm.mobile.core.designsystem.sheetmotion.rememberSheetExit
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionEvents
import com.novelrealm.mobile.core.ui.comment.discussion.backAction
import com.novelrealm.mobile.core.ui.comment.list.DiscussionLayout
import com.novelrealm.mobile.core.ui.comment.list.DiscussionPanel
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialUiState

private const val RESTING_HEIGHT = 0.65f

@Composable
internal fun PassageThreadSheet(uiState: PassageSocialUiState, palette: ReactionPalette,
    onAction: (PassageSocialAction) -> Unit) {
    val exit = rememberSheetExit { onAction(PassageSocialAction.CloseThread) }
    val state = uiState.withPendingRemovals()
    val discussion = state.discussion
    val send = { action: DiscussionAction -> onAction(PassageSocialAction.Comment(action)) }

    materialAppearance().AdaptiveSheet(exit) {
        BackHandler {
            if (discussion.composerOpen && !discussion.isSending) send(discussion.backAction()) else exit.leave()
        }

        val title = stringResource(R.string.reader_passage_title)
        BoxWithConstraints(Modifier.fillMaxWidth().semantics { paneTitle = title }) {
            val frame = if (discussion.composerOpen && !discussion.isSending) {
                Modifier.fillMaxHeight().statusBarsPadding()
            } else Modifier.fillMaxHeight(RESTING_HEIGHT)

            val layout = DiscussionLayout.Viewport(maxHeight, pinned = {
                ThreadSheetHeader(state.threadCommentCount, quotable = state.moved == null, exit, onAction)
                ThreadPassageNotice(state)
            })

            DiscussionPanel(discussion, layout, DiscussionEvents(palette, send = send), frame)
        }
    }
}
