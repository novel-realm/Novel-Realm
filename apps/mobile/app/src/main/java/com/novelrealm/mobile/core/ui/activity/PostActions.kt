package com.novelrealm.mobile.core.ui.activity

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.gesture.compactTouchTarget
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.motion.rememberPopScale
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Opacity
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.count.compactCount

/**
 * X's row under the words: reply, heart and « Envoyer en message » in three equal slots, each glyph at the start of its
 * slot with its count beside it, then the system share pinned at the end. No glyph moves whatever the counts. The heart
 * and its count are crimson once liked, in every theme. Under a [veil], the server's or its author's mark, no one
 * likes, sends or shares what they have not read: the heart is dimmed and still, and sending and sharing are absent;
 * their slots stay, so nothing moves on reveal.
 */
@Composable
internal fun PostActionRow(post: SocialPostResponse, veil: NrVeilReason?, events: ArticleEvents,
    scale: PostActionScale = PostActionScale.Timeline) {
    val muted = materialAppearance().colors.inkMuted
    val open = veil == null

    Row(Modifier.fillMaxWidth().bleed(scale.bleed).height(scale.row), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            PostAction(
                ActionLook(Icons.Outlined.ChatBubbleOutline, stringResource(R.string.ui_comment_reply_label), muted),
                post.replyCount, scale, events.reply)
        }

        if (post.deleted) return@Row

        Box(Modifier.weight(1f)) {
            HeartAction(post, scale, events.react.takeIf { open })
        }

        Box(Modifier.weight(1f)) {
            events.send?.takeIf { open }?.let {
                ActionGlyph(
                    ActionLook(Icons.AutoMirrored.Outlined.Send, stringResource(R.string.common_send_in_message),
                        muted), scale, it)
            }
        }

        Box(Modifier.width(scale.row)) {
            events.share?.takeIf { open }?.let {
                ActionGlyph(ActionLook(Icons.Outlined.Share, stringResource(R.string.common_share), muted), scale, it)
            }
        }
    }
}

/**
 * The size of a post's action row: [Timeline] in the Fil, [Focused] on the post's page. Each glyph of [icon] sits in a
 * box of [row], which the touch target widens to 48 dp; [bleed] is the air between the glyph and its box, which the row
 * spends past both edges of the words so that the first glyph and the last line up with them.
 */
enum class PostActionScale(val row: Dp, val icon: Dp) {
    Timeline(NrSize.iconState, NrSize.iconCompact),
    Focused(NrSocialGeometry.action, NrSize.iconInline),
    ;

    val bleed: Dp get() = (row - icon) / 2
}

/** Widens the row by [by] past both of its edges, so that the glyphs, not their boxes, line up with the words. */
private fun Modifier.bleed(by: Dp): Modifier = layout { measurable, constraints ->
    val extra = by.roundToPx()
    val wide = constraints.maxWidth + extra * 2
    val placeable = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))

    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

@Composable
private fun HeartAction(post: SocialPostResponse, scale: PostActionScale, onClick: (() -> Unit)?) {
    val label = if (post.reacted) R.string.ui_post_unlike_description else R.string.ui_post_like_description
    val icon = if (post.reacted) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder
    val tint = if (post.reacted) LIKED else materialAppearance().colors.inkMuted
    val look = ActionLook(icon, stringResource(label), tint, rememberPopScale(post.reacted))

    PostAction(look, post.reactionCount, scale, onClick)
}

private data class ActionLook(val icon: ImageVector, val label: String, val tint: Color, val scale: Float = 1f)

@Composable
private fun PostAction(look: ActionLook, count: Long, scale: PostActionScale, onClick: (() -> Unit)?) {
    val alpha = if (onClick == null) Opacity.disabledInk else 1f

    Row(Modifier.alpha(alpha), verticalAlignment = Alignment.CenterVertically) {
        ActionGlyph(look, scale, onClick)

        if (count > 0) {
            NrText(NrTextRole.Meta, compactCount(count), Modifier.semantics { contentDescription = count.toString() },
                NrTextOptions(color = look.tint))
        }
    }
}

@Composable
private fun ActionGlyph(look: ActionLook, scale: PostActionScale, onClick: (() -> Unit)?) {
    Box(Modifier.compactTouchTarget(scale.row, scale.row).clip(NrShape.circle)
        .clickable(onClick != null, role = Role.Button) { onClick?.invoke() }
        .semantics { contentDescription = look.label },
        contentAlignment = Alignment.Center) {
        NrIcon(NrIconSpec(look.icon, null), Modifier.size(scale.icon).scale(look.scale), tint = look.tint)
    }
}

/** The heart once liked, crimson whatever the accent the member chose. */
private val LIKED = NrSharedTokens.Accents.crimson.base
