package com.novelrealm.mobile.core.ui.comment.message

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import com.novelrealm.mobile.core.designsystem.social.NrActionPlacement
import com.novelrealm.mobile.core.designsystem.social.idleInk
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.commentBody
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.comment.thread.ThreadEditor
import com.novelrealm.mobile.core.ui.comment.thread.ThreadFeedback
import com.novelrealm.mobile.core.ui.mention.MentionStyle

private const val AUTHOR_ALPHA = 0.92f
private const val META_ALPHA = 0.64f
private const val BODY_TEXT_ALPHA = 0.9f
private const val READING_ARROW_ALPHA = 0.35f
private const val READING_RAIL_ALPHA = 0.12f
private const val REPLY_RAIL_ALPHA = 0.16f

internal data class CommentAppearance(
    val look: CommentLook,
    val avatarSize: Dp,
    val contentInset: Dp,
    val editor: ThreadEditor?,
    val veil: CommentVeil,
) {
    val foreground get() = look.foreground
}

internal class CommentVeil(val reason: NrVeilReason?, val reveal: () -> Unit)

/** One reveal opens the words and the replies hanging from them, including a highlighted answer. */
@Composable
internal fun ThreadComment.rememberVeil(): CommentVeil {
    var revealed by rememberSaveable(id, spoiler) { mutableStateOf(false) }

    return CommentVeil(if (deleted) null else veil(revealed)) { revealed = true }
}

@Immutable
internal class CommentLook(
    val foreground: Color,
    val meta: Color,
    body: TextStyle,
    replies: Boolean,
) {
    val timeRole = if (replies) NrTextRole.Detail else NrTextRole.Meta
    val words = if (replies) MentionStyle(body, weight = FontWeight.Normal) else MentionStyle(body)
    val replyAvatar = if (replies) NrSocialGeometry.replyAvatar else NrSpace.xxl
    val author = if (replies) foreground else foreground.copy(alpha = AUTHOR_ALPHA)
    val arrow = if (replies) meta else foreground.copy(alpha = READING_ARROW_ALPHA)
    val authorWeight = if (replies) FontWeight.Bold else FontWeight.SemiBold
    val bodyGap = if (replies) NrSpace.none else NrSpace.hair
    val rowEnd = if (replies) NrSpace.none else NrSpace.xs
    val railColor = foreground.copy(alpha = if (replies) REPLY_RAIL_ALPHA else READING_RAIL_ALPHA)
    val railStroke = if (replies) NrSpace.hair else NrSocialGeometry.threadRail
    val toggleWeight = if (replies) FontWeight.Medium else FontWeight.SemiBold
}

@Composable
internal fun ThreadFeedback.rememberCommentLook(foreground: Color): CommentLook {
    val replies = this is ThreadFeedback.Hearts
    val typography = MaterialTheme.typography
    val meta = if (replies) NrActionPlacement.Reply.idleInk() else foreground.copy(alpha = META_ALPHA)

    return remember(foreground, meta, typography, replies) {
        val body = if (replies) typography.bodyMedium.copy(color = foreground)
        else typography.commentBody.copy(color = foreground.copy(alpha = BODY_TEXT_ALPHA))

        CommentLook(foreground, meta, body, replies)
    }
}
