package com.novelrealm.mobile.feature.forge.stage

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Curve

private const val ALONE = 320
private const val RESHAPED = 280
private const val DRESSED = 220

/** The shape of the card and whether it has the screen to itself: what makes it glide from one place to another. */
internal data class StagePose(val ratio: CardRatio, val alone: Boolean)

/** Where the card is drawn: it glides to [target] when its [pose] changes, and follows at once what else moves it. */
@Composable
internal fun rememberStageFrame(target: Rect, pose: StagePose, motion: NrMotion): State<Rect> {
    val frame = remember { Animatable(target, Rect.VectorConverter) }
    var settled by remember { mutableStateOf(pose) }

    LaunchedEffect(target, pose) {
        val duration = if (settled.alone != pose.alone) ALONE else RESHAPED
        val still = settled == pose || !motion.decorated
        settled = pose

        if (still) frame.snapTo(target) else frame.animateTo(target, tween(duration, easing = Curve.standard))
    }

    return frame.asState()
}

/** How much of the card has come, from 0 to 1, each time it changes its style or its ground. */
@Composable
internal fun rememberDressing(look: CardLook?, motion: NrMotion): State<Float> {
    val worn = look?.let { it.style to it.ground }
    val shown = remember { Animatable(1f) }
    var last by remember { mutableStateOf<Pair<String, CardGround>?>(null) }

    LaunchedEffect(worn) {
        val first = last == null
        last = worn

        if (first || !motion.decorated) return@LaunchedEffect

        shown.snapTo(0f)
        shown.animateTo(1f, tween(DRESSED, easing = Curve.standard))
    }

    return shown.asState()
}
