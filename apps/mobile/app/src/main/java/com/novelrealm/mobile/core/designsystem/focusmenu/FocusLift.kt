package com.novelrealm.mobile.core.designsystem.focusmenu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.novelrealm.mobile.core.designsystem.haptics.NrHaptics
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The longest wait for the window of the overlay, on a phone that would not tell when it is drawn. */
private const val WINDOW_WAIT = 300L

/** How far the item has lifted. One made [raised], as when the window is resized, neither moves nor vibrates again. */
@Stable
internal class FocusLift(raised: Boolean) {
    val progress = Animatable(if (raised) 1f else 0f)

    /** How far the copy has gone, from the place of the item to the one that leaves room for its actions. */
    val travel = Animatable(if (raised) 1f else 0f)
    var shown by mutableStateOf(raised)
        private set

    /** Whether the copy is on screen, over the item, which hides then. */
    var covered by mutableStateOf(raised)
        private set

    fun cover() {
        covered = shown
    }

    suspend fun raise(motion: NrMotion, haptics: NrHaptics) {
        if (progress.value == 1f) return

        shown = true
        haptics.longPress()
        // A rise that starts before the window of the overlay is on screen is over before it shows.
        withTimeoutOrNull(WINDOW_WAIT) { snapshotFlow { covered }.first { it } }
        move(1f, openingSpec(motion), motion.resizeSpring())
    }

    suspend fun lower(motion: NrMotion) {
        if (!shown) return

        move(0f, motion.effect(Duration.exit), motion.effect(Duration.exit))
        shown = false
        covered = false
    }

    private suspend fun move(to: Float, lifting: AnimationSpec<Float>, travelling: AnimationSpec<Float>) =
        coroutineScope {
            launch { travel.animateTo(to, travelling) }
            progress.animateTo(to, lifting)
        }
}

private fun openingSpec(motion: NrMotion): AnimationSpec<Float> = when (motion) {
    NrMotion.Full -> motion.controlSpring()
    NrMotion.Reduced -> tween(Duration.fast)
    NrMotion.Instant -> snap()
}
