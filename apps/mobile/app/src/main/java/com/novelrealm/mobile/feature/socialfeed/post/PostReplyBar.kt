package com.novelrealm.mobile.feature.socialfeed.post

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.novelrealm.mobile.core.designsystem.appbar.pageChromeColor
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.core.ui.avatar.identity
import com.novelrealm.mobile.core.ui.composer.ComposerBar
import com.novelrealm.mobile.core.ui.composer.ComposerBarActions
import com.novelrealm.mobile.core.ui.composer.ComposerBarContent
import com.novelrealm.mobile.core.ui.discussion.DiscussionError
import com.novelrealm.mobile.feature.socialfeed.interaction.PostAction
import com.novelrealm.mobile.feature.socialfeed.interaction.PostUiState
import kotlinx.coroutines.flow.first

/**
 * The reply bar under a post, the shared one of the app's discussions: plain words, so no « @ », no GIF and no emoji
 * row, one line that grows to four. A request to reply waits until the field is visible to open the keyboard.
 * The words stay on the phone until the server has them, then leave with a confirming tick; the reason a reply did not
 * leave stands above them.
 */
@Composable
internal fun PostReplyBar(page: PostUiState, local: PostPageState, send: (PostAction) -> Unit) {
    val post = page.post ?: return
    var acknowledged by rememberSaveable { mutableStateOf(page.sent) }
    val focusRequester = remember { FocusRequester() }
    val me = page.me
    val haptics = rememberNrHaptics()
    val keyboard = LocalSoftwareKeyboardController.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(local.focusReply) {
        if (local.focusReply) {
            lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
            withFrameNanos { }
            focusRequester.requestFocus()
            keyboard?.show()
            local.focusReply = false
        }
    }

    SideEffect(page.sent) {
        if (acknowledged != page.sent) {
            acknowledged = page.sent
            haptics.confirm()
        }
    }

    val hint = if (post.deleted || page.deleting.isNotEmpty()) {
        stringResource(com.novelrealm.mobile.R.string.reader_comment_reply_hint)
    } else {
        stringResource(com.novelrealm.mobile.R.string.feed_reply_hint, post.author.identity.displayName())
    }

    Column(Modifier.fillMaxWidth().background(pageChromeColor())
        .padding(horizontal = NrSpace.md, vertical = NrSpace.sm)) {
        page.replyError?.let { DiscussionError(it.resolve()) }
        ComposerBar(ComposerBarContent(page.reply, hint, AvatarIdentity(me?.id, me?.pseudo, me?.avatarUrl),
            MAX_REPLY_LENGTH, canSend = page.reply.isNotBlank() && !page.busy, sending = page.sendingReply,
            quickEmoji = false, mentionButton = false),
            ComposerBarActions({ text, _ -> send(PostAction.WriteReply(text)) },
                { send(PostAction.Reply(post.id, page.revealed, page.reply)) }, onGif = null),
            focusRequester)
    }
}

private const val MAX_REPLY_LENGTH = 2_000
