package com.novelrealm.mobile.core.carddraw.picture.analysis

import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val COLUMNS = 54
private const val SIDE = 3
private const val TOP_START = .05
private const val TOP_END = .42
private const val BOTTOM_START = .52
private const val BOTTOM_END = .88
private const val TOP_BIAS = 1.05

fun calmPlace(pictures: CardPictures, picture: CardPicture, height: Int): CardPlace {
    val bitmap = pictures.bitmap ?: return CardPlace.TOP
    val crop = pictures.crop(picture, CardPress.WIDTH, height.toFloat())
    val rows = (height * COLUMNS / CardPress.WIDTH).roundToInt()

    return calmPlace(bitmap.sample(crop, COLUMNS, rows))
}

internal fun calmPlace(sample: PictureSample): CardPlace {
    val light = sample.brightness()
    val top = light.activity(TOP_START, TOP_END)
    val bottom = light.activity(BOTTOM_START, BOTTOM_END)

    return if (top <= bottom * TOP_BIAS) CardPlace.TOP else CardPlace.BOTTOM
}

private fun FloatArray.activity(start: Double, end: Double): Double {
    val rows = size / COLUMNS
    val first = (start * rows).toInt()
    val limit = minOf(rows - 1, ceil(end * rows).toInt())
    var edges = 0.0
    var sum = 0.0
    var squares = 0.0
    var count = 0

    for (row in first until limit) {
        for (column in SIDE until COLUMNS - SIDE - 1) {
            val index = row * COLUMNS + column
            val value = this[index].toDouble()

            edges += abs(value - this[index + 1]) + abs(value - this[index + COLUMNS])
            sum += value
            squares += value * value
            count++
        }
    }

    val mean = sum / count
    val deviation = sqrt((squares / count - mean * mean).coerceAtLeast(0.0))

    return edges / count + deviation / 2
}
