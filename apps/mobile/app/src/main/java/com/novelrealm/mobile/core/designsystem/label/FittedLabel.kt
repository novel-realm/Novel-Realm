package com.novelrealm.mobile.core.designsystem.label

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.times

private const val FIT_ATTEMPTS = 4

private data class FitKey(val titles: List<String>, val style: TextStyle, val width: Int, val density: Float,
    val fontScale: Float)

/**
 * The fitted label styles of the process. The bar of the tabs is composed afresh at each return from a full-screen
 * screen, and measuring its five labels again cost a few milliseconds of that frame. Composition runs on the main
 * thread only, and the keys are a handful: one per width and font scale the bar was shown at.
 */
private val fittedLabels = HashMap<FitKey, TextStyle>()

/**
 * The largest [style] at which every one of [titles] shows whole on one line of [cell], measured once per process for
 * each width and font scale.
 */
@Composable
internal fun rememberFittedLabel(titles: List<String>, cell: Dp, style: TextStyle): TextStyle {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    return remember(titles, measurer, cell, style, density) {
        val width = with(density) { cell.toPx() }.toInt().coerceAtLeast(1)

        fittedLabels.getOrPut(FitKey(titles, style, width, density.density, density.fontScale)) {
            measurer.fit(titles, style, width, density)
        }
    }
}

// Letter spacing must shrink with the type or long translations still overflow at large font scales.
private fun TextMeasurer.fit(titles: List<String>, style: TextStyle, width: Int, density: Density): TextStyle {
    var fitted = style

    repeat(FIT_ATTEMPTS) {
        val widest = titles.maxOfOrNull { title -> measure(title, fitted, maxLines = 1, density = density).size.width }
            ?: 0

        if (widest <= width) return fitted

        val ratio = width.toFloat() / widest
        val spacing = fitted.letterSpacing.takeIf { letters -> letters.isSpecified }?.times(ratio)
            ?: fitted.letterSpacing

        fitted = fitted.copy(fontSize = fitted.fontSize * ratio, letterSpacing = spacing)
    }

    return fitted
}
