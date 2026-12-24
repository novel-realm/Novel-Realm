package com.novelrealm.mobile.feature.auth.stage

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

private const val GLOW_LIGHT = 0.10f
private const val GLOW_DARK = 0.16f

// Behind the brand, at the top of both forms.
private val GLOW_CENTER = 96.dp
private const val GLOW_WIDTH = 0.8f
private const val GLOW_EDGE = 0.98f
private const val GLOW_HALF = 0.35f

/**
 * The room of the sign-in and of the sign-up: a halo of the accent behind the brand, and the switch from one form to
 * the other as a crossfade. Both forms set the brand and the action at the same places, so that only the fields between
 * them fade.
 */
@Composable
internal fun AuthStage(
    registering: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable (registering: Boolean) -> Unit,
) {
    val appearance = materialAppearance()
    val glow = MaterialTheme.colorScheme.primary.copy(alpha = if (appearance.dark) GLOW_DARK else GLOW_LIGHT)
    val fade = appearance.motion.effect<Float>(Duration.fadeThrough)

    AnimatedContent(registering, modifier.fillMaxSize().halo(glow), label = "auth form",
        transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) }) { shown ->
        content(shown)
    }
}

/**
 * The frame clips the page under the status bar, so the halo fades out before the top edge, where a colour cut by the
 * bar would show as a line. It hangs from the top like the form: the keyboard, which shortens the page, leaves it.
 */
private fun Modifier.halo(glow: Color): Modifier = drawBehind {
    val center = Offset(size.width / 2, GLOW_CENTER.toPx())
    val reach = minOf(size.width * GLOW_WIDTH, center.y * GLOW_EDGE)
    val half = glow.copy(alpha = glow.alpha * GLOW_HALF)

    drawRect(Brush.radialGradient(listOf(glow, half, NrPigment.transparent), center, reach))
}
