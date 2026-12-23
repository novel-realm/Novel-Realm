package com.novelrealm.mobile.core.ui.emoji.reaction

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import com.novelrealm.mobile.core.designsystem.motion.rememberReducedMotion
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.count.compactCount

/** A count whose digits roll up when it grows and down when it shrinks, as the counters of the social apps. */
@Composable
fun RollingCount(count: Long, style: TextStyle, modifier: Modifier = Modifier) {
    val reducedMotion = rememberReducedMotion()

    AnimatedContent(
        targetState = count,
        transitionSpec = { rollingTransition(up = targetState > initialState, reducedMotion = reducedMotion) },
        label = "rollingCount",
        modifier = modifier,
    ) { value ->
        NrText(NrTextRole.Inherit, compactCount(value), options = NrTextOptions(style = style))
    }
}

private fun rollingTransition(up: Boolean, reducedMotion: Boolean): ContentTransform {
    if (reducedMotion) return EnterTransition.None togetherWith ExitTransition.None

    val enter = slideInVertically { height -> if (up) height else -height } + fadeIn()
    val exit = slideOutVertically { height -> if (up) -height else height } + fadeOut()

    return ContentTransform(enter, exit, sizeTransform = SizeTransform(clip = false))
}
