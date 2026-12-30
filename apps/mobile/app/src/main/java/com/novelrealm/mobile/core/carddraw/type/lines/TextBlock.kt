package com.novelrealm.mobile.core.carddraw.type.lines

import com.novelrealm.mobile.core.data.card.recipe.CardRange

internal data class Token(
    val text: String,
    val range: CardRange,
    val paragraph: Boolean = false,
    val spaced: Boolean = true,
    val context: Boolean = false,
)

internal data class MeasuredWord(val token: Token, val width: Float, val space: Float) {
    val gap: Float get() = if (token.spaced) space else 0f
}

internal data class TypeMetrics(
    val cap: Float,
    val xHeight: Float,
    val leading: Float,
    val maximum: Float,
    val initial: Initial? = null,
    val dense: Boolean = false,
) {
    val indent: Float get() = initial?.width ?: 0f
}

internal data class Initial(val text: String, val scale: Float, val width: Float)

internal data class Row(
    val start: Int,
    val end: Int,
    val width: Float,
    val baseline: Float,
    val size: Float,
    val indent: Float = 0f,
)

internal data class TextBlock(val rows: List<Row>, val size: Float) {
    val height: Float get() = rows.lastOrNull()?.baseline ?: 0f
}
