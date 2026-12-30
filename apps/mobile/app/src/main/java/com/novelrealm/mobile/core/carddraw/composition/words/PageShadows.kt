package com.novelrealm.mobile.core.carddraw.composition.words

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.novelrealm.mobile.core.carddraw.stroke.CardRandom
import com.novelrealm.mobile.core.carddraw.type.setting.SetWord
import kotlin.math.roundToInt

private const val ADVANCE = .43f
private const val WEIGHT = .058f
private const val HEIGHT = .44f
private const val RISE = .2f
private const val FALL = .16f
private const val ROUNDED = .54
private const val ASCENDER = .28
private const val DESCENDER = .16

// Use the rhythm of stems, bowls and descenders when the chapter cannot supply the surrounding lines.
internal fun Canvas.impression(word: SetWord, baseline: Float, paint: Paint) {
    val size = paint.textSize
    val width = word.width
    val count = maxOf(1, (width / (size * ADVANCE)).roundToInt())
    val step = width / count
    val random = CardRandom((word.x + baseline).toInt())
    val path = Path()
    val pen = Paint(paint).apply {
        style = Paint.Style.STROKE
        strokeWidth = size * WEIGHT
    }

    val top = baseline - size * HEIGHT

    repeat(count) { index ->
        val x = word.x + index * step + pen.strokeWidth
        val right = x + step - 2 * pen.strokeWidth
        val up = if (random() < ASCENDER) size * RISE else 0f
        val down = if (random() < DESCENDER) size * FALL else 0f

        if (random() < ROUNDED) {
            path.addOval(x, top, right, baseline, Path.Direction.CW)
            path.moveTo(x, top - up)
            path.lineTo(x, baseline + down)
        } else {
            path.moveTo(x, baseline + down)
            path.lineTo(x, top - up)
            path.moveTo(x, top + size * RISE)
            path.cubicTo(x, top, right, top, right, top + size * RISE)
            path.lineTo(right, baseline)
        }
    }

    drawPath(path, pen)
}
