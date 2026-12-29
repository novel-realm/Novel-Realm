package com.novelrealm.mobile.core.designsystem.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance

private const val SELECTION_START = 0.7f
private const val HEART_START = 0.6f
private const val HEART_PEAK = 1.2f
private const val HEART_PEAK_MILLIS = 150
private const val HEART_POP_MILLIS = 250

internal enum class NrPop(val start: Float) { Selection(SELECTION_START), Heart(HEART_START) }

private val ease = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
private val heartPop = keyframes {
    durationMillis = HEART_POP_MILLIS
    NrPop.Heart.start at 0 using ease
    HEART_PEAK at HEART_PEAK_MILLIS using ease
}

@Composable
internal fun rememberPopScale(lit: Boolean, owner: NrAppearance, pop: NrPop = NrPop.Selection): Float {
    val motion = owner.motion
    val scale = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(lit) }

    LaunchedEffect(lit, motion) {
        val activated = lit && !previous
        previous = lit

        if (activated && motion == NrMotion.Full) {
            scale.snapTo(pop.start)
            scale.animateTo(1f, if (pop == NrPop.Heart) heartPop else motion.selectionSpring())
        } else {
            scale.snapTo(1f)
        }
    }

    return scale.value
}
