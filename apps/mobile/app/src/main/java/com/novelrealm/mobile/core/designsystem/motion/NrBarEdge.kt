package com.novelrealm.mobile.core.designsystem.motion

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration

private const val FADE_MILLIS = 150

enum class NrBarEdge {
    Top, Bottom;

    private fun outside(height: Int) = if (this == Top) -height else height

    fun enter(motion: NrMotion): EnterTransition = if (motion.decorated) {
        slideInVertically(tween(Duration.fadeThrough), ::outside) + fadeIn(tween(FADE_MILLIS))
    } else EnterTransition.None

    fun exit(motion: NrMotion, minimumTravelPx: Int = 0): ExitTransition = if (motion.decorated) {
        slideOutVertically(tween(Duration.fadeThrough)) { outside(maxOf(it, minimumTravelPx)) } +
            fadeOut(tween(FADE_MILLIS))
    } else ExitTransition.None
}
