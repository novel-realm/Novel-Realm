package com.novelrealm.mobile.core.designsystem.social

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.motion.rememberReducedMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance

private const val HEART_BURST_MILLIS = 450
private const val THUMB_BURST_MILLIS = 400
private const val BURST_PEAK = 1.2f
private const val BURST_GROW_END = 0.45f
private const val BURST_SETTLE_END = 0.7f

internal enum class NrLikeMark(val icon: ImageVector, val duration: Int) {
    Heart(Icons.Filled.Favorite, HEART_BURST_MILLIS),
    Thumb(Icons.Filled.ThumbUp, THUMB_BURST_MILLIS),
}

@Composable
internal fun NrAppearance.NrLikeBurst(mark: NrLikeMark, bursts: Int, tint: Color) {
    val reducedMotion = rememberReducedMotion(owner = this)

    if (bursts == 0 || reducedMotion) return

    val progress = remember { Animatable(1f) }

    LaunchedEffect(bursts) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(mark.duration, easing = LinearEasing))
    }

    val value = progress.value

    if (value >= 1f) return

    NrIcon(
        NrIconSpec(mark.icon),
        Modifier
            .size(NrSpace.none)
            .wrapContentSize(unbounded = true)
            .size(NrSocialGeometry.action)
            .graphicsLayer {
                val scale = burstScale(value)
                scaleX = scale
                scaleY = scale
                alpha = burstAlpha(value)
            },
        tint = tint,
    )
}

private fun burstScale(progress: Float): Float = when {
    progress < BURST_GROW_END -> BURST_PEAK * progress / BURST_GROW_END
    progress < BURST_SETTLE_END ->
        BURST_PEAK - (BURST_PEAK - 1f) * (progress - BURST_GROW_END) / (BURST_SETTLE_END - BURST_GROW_END)
    else -> 1f
}

private fun burstAlpha(progress: Float): Float =
    if (progress < BURST_SETTLE_END) 1f else 1f - (progress - BURST_SETTLE_END) / (1f - BURST_SETTLE_END)
