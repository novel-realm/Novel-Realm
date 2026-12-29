package com.novelrealm.mobile.core.ui.comment.actions

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.count.NrRollingCount
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.motion.rememberPopScale
import com.novelrealm.mobile.core.designsystem.social.NrLikeBurst
import com.novelrealm.mobile.core.designsystem.social.NrLikeMark
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Opacity
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment

private const val IDLE_ALPHA = 0.64f
private const val DISLIKED_ALPHA = 0.92f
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

            if (direction == VoteDirection.Up) {
                this@VoteButton.NrLikeBurst(NrLikeMark.Thumb, spec.likeBursts, ink.accent)
            }
        }

        if (direction.showsCount) this@VoteButton.VoteCount(direction.countOf(comment), tint, active)
    }
}

@Composable
private fun NrAppearance.VoteCount(count: Long, tint: Color, active: Boolean) {
    val style = MaterialTheme.typography.labelMedium.copy(color = tint, fontFeatureSettings = "tnum",
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)

    NrRollingCount(count, style, Modifier.padding(start = NrSpace.xs), this)
}
