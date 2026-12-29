package com.novelrealm.mobile.core.designsystem.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import kotlin.math.roundToInt

/**
 * Glides from the height shown to that of the content each time it goes on to another [step]. Any other change of
 * height, as under a keyboard that rises, is followed at once.
 */
@Composable
internal fun Modifier.nrGlideHeight(step: Any): Modifier {
    val motion = materialAppearance().motion
    val glide = remember { HeightGlide(step) }

    LaunchedEffect(step) { glide.run(motion) }

    return clipToBounds().layout { measurable, constraints ->
        val content = measurable.measure(constraints)
        val height = glide.height(step, content.height).coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(content.width, height) { content.place(0, 0) }
    }
}

/** What is left, from 1 to 0, of the gap between the height before the step and the height after it. */
private class HeightGlide(private var step: Any) {
    private val left = Animatable(0f)
    private var shown = 0
    private var gap = 0
    private var ready = true

    fun height(next: Any, target: Int): Int {
        val share = left.value

        if (next != step) {
            step = next
            gap = shown - target
            ready = false
        }

        shown = target + (gap * if (ready) share else 1f).roundToInt()

        return shown
    }

    suspend fun run(motion: NrMotion) {
        if (gap == 0) return

        left.snapTo(1f)
        ready = true
        left.animateTo(0f, motion.resizeSpring())
    }
}
