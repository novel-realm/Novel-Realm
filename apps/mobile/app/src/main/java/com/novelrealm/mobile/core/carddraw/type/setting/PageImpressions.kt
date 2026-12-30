package com.novelrealm.mobile.core.carddraw.type.setting

import com.novelrealm.mobile.core.carddraw.type.lines.MeasuredWord
import com.novelrealm.mobile.core.carddraw.type.lines.Token
import com.novelrealm.mobile.core.data.card.recipe.CardRange

// Word advances in ems preserve the page's rhythm without supplying invented chapter text.
private val above = floatArrayOf(
    1.12f, 2.715f, 2.525f, 2.995f, 1.635f, 2.495f, 1.82f, 1.255f, 0.84f, 4.07f,
    2.835f, 2.505f, 0.505f, 0.77f, 3.905f, 3.725f, 1.84f, 1.07f, 3.63f, 1.975f,
    3.475f, 1.365f, 0.77f, 2.815f, 2.78f, 2.355f, 3.005f,
)

private val below = floatArrayOf(
    2.03f, 1.07f, 4.015f, 1.1f, 2.125f, 3.495f, 1.485f, 0.77f, 3.265f, 1.07f,
    1.295f, 2.72f, 0.84f, 0.53f, 4.5f, 4.33f, 2.415f, 1.625f, 0.77f, 2.205f,
    2.285f, 2.495f, 0.505f, 1.965f, 1.965f, 1.07f, 3.72f, 0.84f, 1.875f, 2.52f,
    0.95f, 1.625f, 4.85f, 2.06f, 1.405f, 4.325f, 1.26f, 2.05f, 1.15f, 3.23f,
    1.635f, 2.365f, 1.965f, 2.58f, 3.58f,
)

private val blank = Token("", CardRange(0, 0), context = true)

internal fun pageImpressions(before: Boolean, space: Float): List<MeasuredWord> {
    val advances = if (before) above else below

    return advances.map { MeasuredWord(blank, it, space) }
}
