package com.novelrealm.mobile.feature.reader.passage.thread

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.composer.ConfirmSent
import com.novelrealm.mobile.core.ui.discussion.DiscussionError
import com.novelrealm.mobile.feature.reader.chapter.ReaderAction
import com.novelrealm.mobile.feature.reader.overlay.EmojiRainAnimation
import com.novelrealm.mobile.feature.reader.page.CoverPageEffect
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialViewModel
import com.novelrealm.mobile.feature.reader.passage.text.passagesKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private const val REACTION_ERROR_MILLIS = 4_000L

/** What the reader hands to the panel of the passages: the [thread] it was opened for, and the [motion] it allows. */
@Immutable
internal data class PassageOverlay(val thread: PassageSocialAction.OpenThread?, val motion: NrMotion)

/**
 * What the passages lay over the page: the error of a reaction made on the text, the thread sheet of a passage with
 * the GIF picker of its composer, and the rain that acknowledges a reaction. The panel shares the ViewModel of the
 * text of the chapter, whose paragraphs open the threads; the quote of a passage and a profile go to the screen.
 */
@Composable
internal fun BoxScope.PassageOverlayPanel(
    screen: ReaderScreenState,
    overlay: PassageOverlay,
    onAction: (ReaderAction) -> Unit,
    viewModel: PassageSocialViewModel = viewModel(
        key = passagesKey(screen.chapterId),
        factory = PassageSocialViewModel.factory(screen.chapterId),
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ConfirmSent(uiState.discussion.isSending, uiState.discussion.highlightedCommentId)

    ThreadOpeningEffect(overlay.thread) {
        viewModel.onAction(it)
        onAction(ReaderAction.ThreadOpened)
    }

    val threadOpen = uiState.threadBlock != null

    uiState.reactionError?.let { message ->
        ReactionErrorBanner(
            message = message.resolve(),
            onDismiss = { viewModel.onAction(PassageSocialAction.ReactionErrorShown) },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    CoverPageEffect(covering = threadOpen, chrome = screen.chrome)

    if (threadOpen) {
        PassageThreadSheet(uiState, screen.palette) { action ->
            val comment = (action as? PassageSocialAction.Comment)?.action

            when {
                action == PassageSocialAction.QuoteThreadBlock -> {
                    uiState.threadBlock?.let(screen::quotedBlock)?.let { onAction(ReaderAction.Quote(it)) }
                    viewModel.onAction(PassageSocialAction.CloseThread)
                }
                comment is DiscussionAction.OpenUser -> onAction(ReaderAction.OpenUser(comment.userId))
                else -> viewModel.onAction(action)
            }
        }
    }

    // The celebration acknowledges a reaction whose panel just closed. It catches no gesture: taps go through it.
    uiState.celebration?.let { emoji ->
        EmojiRainAnimation(emoji = emoji, motion = overlay.motion, onDone =
            { viewModel.onAction(PassageSocialAction.CelebrationShown) })
    }
}

/** Opens the [thread] the reader was opened for with [onOpen], once the screen has settled. */
@Composable
private fun ThreadOpeningEffect(thread: PassageSocialAction.OpenThread?,
    onOpen: (PassageSocialAction.OpenThread) -> Unit) {
    val open by rememberUpdatedState(onOpen)
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(thread) {
        if (thread == null) return@LaunchedEffect

        // A sheet shown while the reader still slides in stays hidden: it opens once the screen settled.
        lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
        open(thread)
    }
}

/** A reaction made on the page fails on the page, the thread sheet being closed; the banner clears itself. */
@Composable
private fun ReactionErrorBanner(message: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(message) {
        delay(REACTION_ERROR_MILLIS)
        currentOnDismiss()
    }

    DiscussionError(message, modifier.navigationBarsPadding().padding(horizontal = NrSpace.lg, vertical = NrSize.bar))
}
