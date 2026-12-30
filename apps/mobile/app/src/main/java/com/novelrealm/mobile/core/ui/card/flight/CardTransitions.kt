package com.novelrealm.mobile.core.ui.card.flight

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeOut
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration

private const val OPENING = 320

internal fun NrMotion.cardArrival(): FiniteAnimationSpec<Float> = effect(OPENING)

internal fun NrMotion.cardDeparture(): FiniteAnimationSpec<Float> = effect(Duration.enter)

/** A card shown alone comes over a screen that keeps its place until it is covered. */
fun NrMotion.cardOver(): ContentTransform {
    val covered = when (this) {
        NrMotion.Full -> fadeOut(snap(OPENING))
        NrMotion.Reduced -> fadeOut(snap(Duration.fast))
        NrMotion.Instant -> ExitTransition.None
    }

    return ContentTransform(EnterTransition.None, covered, sizeTransform = null)
}

/** The card goes back over the screen it came from; it leaves once its own flight ends. */
fun cardBack() = ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)
