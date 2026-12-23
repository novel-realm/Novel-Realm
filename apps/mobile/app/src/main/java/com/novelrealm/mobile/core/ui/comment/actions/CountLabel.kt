package com.novelrealm.mobile.core.ui.comment.actions

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.novelrealm.mobile.core.designsystem.motion.rememberReducedMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.ui.count.compactCount

/**
 * The count beside an action, hidden at 0. Its digits roll up when it grows and down when it shrinks, so a vote reads
 * as a change rather than a jump; the tabular figures keep the width still while they roll.
 */
@Composable
internal fun NrAppearance.RollingCount(count: Long, color: Color, active: Boolean) {
    val reducedMotion = rememberReducedMotion(owner = this)

    AnimatedContent(
        targetState = count,
        transitionSpec = { countTransition(initialState, targetState, reducedMotion) },
        label = "rollingCount",
    ) { shown ->
        if (shown > 0) {
            NrText(NrTextRole.Inherit, compactCount(shown),
                Modifier.padding(start = NrSpace.xs), NrTextOptions(
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal, color = color))
        }
    }
}

private fun countTransition(from: Long, to: Long, reducedMotion: Boolean): ContentTransform {
    if (reducedMotion) return ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)

    val direction = if (to > from) 1 else -1
    val enter = slideInVertically(tween(Duration.normal)) { height -> height * direction } +
        fadeIn(tween(Duration.normal))
    val exit = slideOutVertically(tween(Duration.normal)) { height -> -height * direction } +
        fadeOut(tween(Duration.fast))

    return ContentTransform(enter, exit, sizeTransform = SizeTransform(clip = true))
}
