package com.novelrealm.mobile.core.ui.activity

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.social.NrActionPlacement.Post
import com.novelrealm.mobile.core.designsystem.social.NrHeart
import com.novelrealm.mobile.core.designsystem.social.NrHeartSpec
import com.novelrealm.mobile.core.designsystem.social.NrLikeGesture
import com.novelrealm.mobile.core.designsystem.social.NrSocialAction
import com.novelrealm.mobile.core.designsystem.social.rememberLikeGesture
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason

@Composable
internal fun ArticleEvents.rememberPostLike(post: SocialPostResponse, veil: NrVeilReason?): NrLikeGesture? =
    if (format == PostFormat.Opened && veil == null && !post.deleted) rememberLikeGesture(post.id) else null

@Composable
internal fun PostActionRow(post: SocialPostResponse, veil: NrVeilReason?, events: ArticleEvents, bursts: Int = 0) {
    val open = veil == null

    Row(Modifier.fillMaxWidth().bleed(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Post.NrSocialAction(Icons.Outlined.ChatBubbleOutline, stringResource(R.string.ui_comment_reply_label),
                post.replyCount, events.reply)
        }

        if (post.deleted) return@Row

        Box(Modifier.weight(1f)) {
            Post.NrHeart(NrHeartSpec(post.reacted, post.reactionCount, bursts), events.react.takeIf { open },
                events.onShowLikes?.let { show -> { show(post.id, post.reactionCount) } })
        }

        Box(Modifier.weight(1f)) {
            events.send?.takeIf { open }?.let {
                Post.NrSocialAction(Icons.AutoMirrored.Outlined.Send, stringResource(R.string.common_send_in_message),
                    0, it)
            }
        }

        Box(Modifier.width(NrSize.touch)) {
            events.share?.takeIf { open }?.let {
                Post.NrSocialAction(Icons.Outlined.Share, stringResource(R.string.common_share), 0, it)
            }
        }
    }
}

// The outer icons line up with the text while their touch targets extend into the margins.
private fun Modifier.bleed(): Modifier = layout { measurable, constraints ->
    val start = ((NrSize.touch - Post.icon) / 2).roundToPx()
    val wide = constraints.maxWidth + start + NrSpace.md.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))

    layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(-start, 0) }
}
