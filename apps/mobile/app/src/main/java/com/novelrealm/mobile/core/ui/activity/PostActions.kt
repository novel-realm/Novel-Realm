package com.novelrealm.mobile.core.ui.activity

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.motion.rememberPopScale
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.tonal.contrastOf
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.count.compactCount

private const val COUNT_CONTRAST = 4.5

@Composable
internal fun PostActionRow(post: SocialPostResponse, veil: NrVeilReason?, events: ArticleEvents) {
    val colors = materialAppearance().colors
    val muted = remember(colors) {
        colors.inkMuted.takeIf { contrastOf(it.toArgb(), colors.canvas.toArgb()) >= COUNT_CONTRAST } ?: colors.ink
    }

    val open = veil == null

    Row(Modifier.fillMaxWidth().bleed(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            PostAction(ActionLook(Icons.Outlined.ChatBubbleOutline, stringResource(R.string.ui_comment_reply_label),
                muted), post.replyCount, events.reply)
        }

        if (post.deleted) return@Row

        Box(Modifier.weight(1f)) {
            HeartAction(post, muted, events.react.takeIf { open })
        }

        Box(Modifier.weight(1f)) {
            events.send?.takeIf { open }?.let {
                PostAction(ActionLook(Icons.AutoMirrored.Outlined.Send,
                    stringResource(R.string.common_send_in_message), muted), 0, it)
            }
        }

        Box(Modifier.width(NrSize.touch)) {
            events.share?.takeIf { open }?.let {
                PostAction(ActionLook(Icons.Outlined.Share, stringResource(R.string.common_share), muted), 0, it)
            }
        }
    }
}

// The outer icons line up with the text while their touch targets extend into the margins.
private fun Modifier.bleed(): Modifier = layout { measurable, constraints ->
    val start = ((NrSize.touch - NrSize.iconInline) / 2).roundToPx()
    val wide = constraints.maxWidth + start + NrSpace.md.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))

    layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(-start, 0) }
}

@Composable
private fun HeartAction(post: SocialPostResponse, muted: Color, onClick: (() -> Unit)?) {
    val label = if (post.reacted) R.string.ui_post_unlike_description else R.string.ui_post_like_description
    val icon = if (post.reacted) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder
    val appearance = materialAppearance()
    val liked = remember(appearance) {
        val crimson = NrSharedTokens.Accents.crimson

        if (!appearance.dark) crimson.inkLight
        else NrSharedTokens.Dark.liked.takeIf {
            contrastOf(it.toArgb(), appearance.colors.canvas.toArgb()) >= COUNT_CONTRAST
        } ?: crimson.light
    }

    val tint = if (post.reacted) liked else muted
    val look = ActionLook(icon, stringResource(label), tint, rememberPopScale(post.reacted), post.reacted)

    PostAction(look, post.reactionCount, onClick)
}

private data class ActionLook(val icon: ImageVector, val label: String, val tint: Color, val scale: Float = 1f,
    val checked: Boolean? = null)

@Composable
private fun PostAction(look: ActionLook, count: Long, onClick: (() -> Unit)?) {
    val target = Modifier.clip(NrShape.medium)
        .clickable(onClick != null, role = Role.Button) { onClick?.invoke() }
        .semantics {
            contentDescription = look.label
            look.checked?.let { toggleableState = ToggleableState(it) }
        }
        .sizeIn(minWidth = NrSize.touch, minHeight = NrSize.touch)
        .padding(start = (NrSize.touch - NrSize.iconInline) / 2)

    FlowRow(target, itemVerticalAlignment = Alignment.CenterVertically, verticalArrangement = Arrangement.Center,
        horizontalArrangement = Arrangement.spacedBy(NrSocialGeometry.countGap)) {
        NrIcon(NrIconSpec(look.icon, null), Modifier.size(NrSize.iconInline).scale(look.scale), tint = look.tint)

        if (count > 0) {
            NrText(NrTextRole.PostMeta, compactCount(count),
                Modifier.semantics { contentDescription = count.toString() },
                NrTextOptions(color = look.tint, maxLines = 1))
        }
    }
}
