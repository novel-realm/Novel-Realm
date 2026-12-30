package com.novelrealm.mobile.core.carddraw.matter

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.scale
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.data.card.recipe.CardMatter

internal const val FULL_GRAIN = 3f
private const val MAX_LEVEL = 3

internal fun grain(canvas: Canvas, strength: Float) = Relief.GRAIN.draw(canvas, strength / FULL_GRAIN)

internal fun texture(canvas: Canvas, kind: CardMatter, strength: Float) {
    when (kind) {
        CardMatter.PAPER -> Relief.PAPER.draw(canvas, strength)
        CardMatter.CLOTH -> Relief.CLOTH.draw(canvas, strength)
        else -> Unit
    }
}

internal fun textureLevel(width: Int): Int {
    var level = 0

    while (level < MAX_LEVEL && width * (2 shl level) < CardPress.WIDTH) level++

    return level
}

internal fun Bitmap.halfSize(): Bitmap = scale(maxOf(1, width / 2), maxOf(1, height / 2))
