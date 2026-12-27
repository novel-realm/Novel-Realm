package com.novelrealm.mobile.core.designsystem.keyboard

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationSource
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt

/**
 * How far the keyboard stands open, from 0 closed to 1 open, following it frame by frame while it slides, both ways.
 * The insets are read only when the returned function runs: called during layout, the keyboard's slide relayouts what
 * reads it without recomposing anything.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun rememberKeyboardOpening(held: Boolean = false): () -> Float {
    if (held) return { 1f }

    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val source = WindowInsets.imeAnimationSource
    val target = WindowInsets.imeAnimationTarget

    return remember(density, ime, source, target) {
        { keyboardOpening(ime.getBottom(density), source.getBottom(density), target.getBottom(density)) }
    }
}

/**
 * The keyboard's height now against its height open, which is the larger end of the slide under way: the target
 * while it opens, the source while it closes, both alike once it rests.
 */
internal fun keyboardOpening(current: Int, source: Int, target: Int): Float {
    val open = maxOf(source, target)

    return if (open == 0) 0f else (current.toFloat() / open).coerceIn(0f, 1f)
}

/**
 * Lays the element out at its height times [opening], clipped and faded alike, so a row that comes with the keyboard
 * grows as the keyboard rises and shrinks as it falls: what sits above it moves with the keyboard, frame by frame,
 * instead of jumping when the keyboard starts or ends.
 */
fun Modifier.revealedBy(opening: () -> Float): Modifier = clipToBounds().layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0))
    val shown = opening()

    layout(placeable.width, (placeable.height * shown).roundToInt()) {
        placeable.placeWithLayer(0, 0) { alpha = shown }
    }
}
