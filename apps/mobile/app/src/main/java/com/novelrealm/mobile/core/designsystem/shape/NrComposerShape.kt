package com.novelrealm.mobile.core.designsystem.shape

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.vector.PathParser
import com.novelrealm.mobile.core.designsystem.spacing.NrSize

/** The caller animates the width. The point folds into the lower end corner as [fraction] goes from 0 to 1. */
@Immutable
data class NrComposerShape(val fraction: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val radius = minOf(size.minDimension, with(density) { NrSize.field.toPx() }) / 2f
        val bar = RoundRect(size.toRect(), CornerRadius(radius))
        val progress = fraction.coerceIn(0f, 1f)

        if (progress == 1f || radius == 0f) return Outline.Rounded(bar)

        val body = Path().apply { addRoundRect(bar) }
        val tail = point(size, radius, progress)
        val outline = Path.combine(PathOperation.Union, body, tail)

        if (layoutDirection == LayoutDirection.Rtl) {
            outline.transform(Matrix().apply {
                translate(size.width, 0f)
                scale(-1f, 1f)
            })
        }

        return Outline.Generic(outline)
    }
}

private const val DIAMETER = 56f
private const val CORNER = 47.8f

private const val POINT = "M52.25 42C52.6 47.4 54.4 51.3 57.4 54C58.6 55.1 57.9 56.9 56.2 56.9" +
    "C50.6 57 45.8 55.4 42 52.25Z"
private val tailPath by lazy { PathParser().parsePathString(POINT).toPath() }

private fun point(size: Size, radius: Float, progress: Float): Path {
    val unit = 2f * radius / DIAMETER
    val inset = (DIAMETER - CORNER * progress) * unit
    val remaining = (1f - progress) * unit

    return Path().apply {
        addPath(tailPath)
        transform(Matrix().apply {
            translate(size.width - inset, size.height - inset)
            scale(remaining, remaining)
        })
    }
}
