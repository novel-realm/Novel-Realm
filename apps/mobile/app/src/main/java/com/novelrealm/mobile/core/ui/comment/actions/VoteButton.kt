package com.novelrealm.mobile.core.ui.comment.actions

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.motion.rememberPopScale
import com.novelrealm.mobile.core.designsystem.motion.rememberReducedMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Opacity
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment

private const val IDLE_ALPHA = 0.64f
private const val DISLIKED_ALPHA = 0.92f
private const val BURST_MILLIS = 400
private const val BURST_PEAK = 1.2f
private const val BURST_GROW_END = 0.45f
private const val BURST_SETTLE_END = 0.7f

private val BurstSize = NrSocialGeometry.action

/**
 * The two thumbs of a message. A like and a dislike are exclusive, and pressing the active one withdraws it: the
 * server applies the same rule. [showsCount] is the one switch between a public dislike count and a private one.
 */
internal enum class VoteDirection(
    val value: Int,
    val icon: ImageVector,
    val activeIcon: ImageVector,
    @param:StringRes val description: Int,
    val showsCount: Boolean,
) {
    Up(1, Icons.Outlined.ThumbUp, Icons.Filled.ThumbUp, R.string.ui_vote_like_description, showsCount = true),
    Down(-1, Icons.Outlined.ThumbDown, Icons.Filled.ThumbDown, R.string.ui_vote_dislike_description, showsCount = true),
    ;

    fun countOf(comment: ThreadComment): Long = if (this == Up) comment.likeCount else comment.dislikeCount

    fun isMyVote(comment: ThreadComment): Boolean = comment.myVote * value > 0

    /** A like lights in the accent; a dislike only darkens, being a private judgement rather than a celebration. */
    fun tint(active: Boolean, enabled: Boolean, ink: ActionInk): Color = when {
        !enabled -> ink.foreground.copy(alpha = Opacity.disabledInk)
        !active -> ink.foreground.copy(alpha = IDLE_ALPHA)
        this == Up -> ink.accent
        else -> ink.foreground.copy(alpha = DISLIKED_ALPHA)
    }
}

/** The colours of the action row: the ink of the surface it lies on, and the accent of a like. */
internal data class ActionInk(val foreground: Color, val accent: Color) {
    val idle: Color get() = foreground.copy(alpha = IDLE_ALPHA)
}

@Composable
internal fun NrAppearance.VoteButton(direction: VoteDirection, spec: CommentActionRowSpec) {
    val comment = spec.comment
    val active = direction.isMyVote(comment)
    val haptics = rememberNrHaptics()
    val ink = ActionInk(spec.foreground, MaterialTheme.colorScheme.primary)
    val tint = direction.tint(active, enabled = spec.onVote != null, ink)
    val pop = rememberPopScale(active, owner = this)
    val vote = spec.onVote?.let { cast ->
        {
            haptics.tick()
            cast(direction.value)
        }
    }

    CompactAction(onClick = vote, modifier = Modifier.semantics { toggleableState = ToggleableState(active) }) {
        Box(contentAlignment = Alignment.Center) {
            NrIcon(NrIconSpec(if (active) direction.activeIcon else direction.icon,
                    stringResource(direction.description)), Modifier
                    .size(NrSize.iconCompact)
                    .graphicsLayer {
                        scaleX = pop
                        scaleY = pop
                    }, tint = tint)

            if (direction == VoteDirection.Up) this@VoteButton.LikeBurst(spec.likeBursts, ink.accent)
        }

        if (direction.showsCount) this@VoteButton.RollingCount(direction.countOf(comment), tint, active)
    }
}

/**
 * The large thumb that pops over the like button after a double tap on the message, as Instagram's heart: it grows
 * past its size, settles, then fades. It takes no room in the row, so the row does not move under it.
 */
@Composable
private fun NrAppearance.LikeBurst(bursts: Int, tint: Color) {
    val reducedMotion = rememberReducedMotion(owner = this)

    if (bursts == 0 || reducedMotion) return

    val progress = remember { Animatable(1f) }

    LaunchedEffect(bursts) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(BURST_MILLIS, easing = LinearEasing))
    }

    val value = progress.value

    if (value >= 1f) return

    NrIcon(NrIconSpec(Icons.Filled.ThumbUp, null), Modifier
            .size(NrSpace.none)
            .wrapContentSize(unbounded = true)
            .size(BurstSize)
            .graphicsLayer {
                val scale = burstScale(value)
                scaleX = scale
                scaleY = scale
                alpha = burstAlpha(value)
            }, tint = tint)
}

private fun burstScale(progress: Float): Float = when {
    progress < BURST_GROW_END -> BURST_PEAK * progress / BURST_GROW_END
    progress < BURST_SETTLE_END ->
        BURST_PEAK - (BURST_PEAK - 1f) * (progress - BURST_GROW_END) / (BURST_SETTLE_END - BURST_GROW_END)
    else -> 1f
}

private fun burstAlpha(progress: Float): Float =
    if (progress < BURST_SETTLE_END) 1f else 1f - (progress - BURST_SETTLE_END) / (1f - BURST_SETTLE_END)
