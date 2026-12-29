package com.novelrealm.mobile.core.designsystem.social

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.zIndex
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.keyboard.rememberSheetAnchor
import com.novelrealm.mobile.core.designsystem.motion.NrPop
import com.novelrealm.mobile.core.designsystem.motion.rememberPopScale
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

@Composable
internal fun NrActionPlacement.NrHeart(spec: NrHeartSpec, onClick: (() -> Unit)?, onShowLikes: (() -> Unit)?) {
    val owner = materialAppearance()
    val haptics = rememberNrHaptics()
    val liked = remember(owner) { owner.heartInk() }
    val tint = if (spec.liked) liked else idleInk()
    val label = if (spec.liked) R.string.ui_post_unlike_description else R.string.ui_post_like_description
    val look = ActionLook(this, stringResource(label), tint, spec.count)
    val hold = onShowLikes?.takeIf { onClick != null && spec.count > 0 }
    val press = remember { MutableInteractionSource() }
    val anchor = hold?.let { rememberSheetAnchor(it) }
    val action = (anchor?.modifier ?: Modifier).combinedClickable(
        interactionSource = press,
        indication = null,
        enabled = onClick != null,
        role = Role.Button,
        onLongClickLabel = hold?.let { stringResource(R.string.ui_show_likes_description) },
        onLongClick = anchor?.open,
        onClick = {
            haptics.tick()
            onClick?.invoke()
        },
    ).semantics { toggleableState = ToggleableState(spec.liked) }

    val image = if (spec.liked) NrLikeMark.Heart.icon else Icons.Outlined.FavoriteBorder
    val hiddenCount = spec.count.takeIf { it == 0L }?.toString()
    val glyph = NrIconSpec(image, hiddenCount, icon)
    val pop = rememberPopScale(spec.liked, owner, NrPop.Heart)

    NrLikeTiming(NrLikeTarget.Heart) {
        SocialAction(look, press, action) {
            Box(Modifier.zIndex(1f), contentAlignment = Alignment.Center) {
                NrIcon(glyph, Modifier.scale(pop), tint)
                owner.NrLikeBurst(NrLikeMark.Heart, spec.bursts, liked)
            }
        }
    }
}

internal fun NrAppearance.heartInk(): Color {
    val crimson = NrSharedTokens.Accents.crimson
    val ink = if (dark) NrSharedTokens.Dark.liked else crimson.inkLight

    return ink.takeIf(::legible) ?: crimson.light.takeIf(::legible) ?: colors.ink
}
