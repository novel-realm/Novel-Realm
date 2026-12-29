package com.novelrealm.mobile.core.designsystem.count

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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import com.novelrealm.mobile.core.designsystem.motion.rememberReducedMotion
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

/**
 * A count whose digits roll up when it grows and down when it shrinks, so that a change reads as one rather than as a
 * jump. At 0 nothing shows, and [modifier] with it: a hidden count takes no room.
 */
@Composable
internal fun NrRollingCount(count: Long, style: TextStyle, modifier: Modifier = Modifier,
    owner: NrAppearance = materialAppearance()) {
    val reducedMotion = rememberReducedMotion(owner)

    AnimatedContent(
        targetState = count,
        transitionSpec = { roll(up = targetState > initialState, reducedMotion) },
        label = "rollingCount",
    ) { shown ->
        if (shown > 0) NrText(NrTextRole.Inherit, compactCount(shown), modifier, NrTextOptions(style = style))
    }
}

private fun roll(up: Boolean, reducedMotion: Boolean): ContentTransform {
    if (reducedMotion) return ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)

    val direction = if (up) 1 else -1
    val enter = slideInVertically(tween(Duration.normal)) { height -> height * direction } +
        fadeIn(tween(Duration.normal))
    val exit = slideOutVertically(tween(Duration.normal)) { height -> -height * direction } +
        fadeOut(tween(Duration.fast))

    return ContentTransform(enter, exit, sizeTransform = SizeTransform(clip = true))
}
