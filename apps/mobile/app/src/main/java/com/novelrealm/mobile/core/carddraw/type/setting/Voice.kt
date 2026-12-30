package com.novelrealm.mobile.core.carddraw.type.setting

import android.graphics.Paint
import android.graphics.Typeface
import com.novelrealm.mobile.core.carddraw.composition.layout.CardRoom
import com.novelrealm.mobile.core.carddraw.picture.font.style

internal const val MEASURE_AT = 100f
private const val BOLD_STEP = 240
private const val HEAVIEST = 800
private const val CONDENSED = .8f
private const val NARROW_COLUMN = .65f
private const val CHARACTER_MEASURE = 1120f
private const val STRIP_SPACING = 1.24f
private const val ANNOTATION_SPACING = 1.13f

internal class BodyFace(room: CardRoom, passage: Passage) {
    private val job = room.job
    private val look = job.look
    val voice = job.pictures.fonts.resolve(look.voice, job.body)
    private val style = voice.style
    private val weight = if (look.bold) minOf(HEAVIEST, style.weight + BOLD_STEP) else style.weight
    private val italic = style.family.italic != style.family.regular && (style.italic != look.italic)

    private val face: Typeface = job.pictures.fonts.face(voice, weight, italic)
    private val width = if (passage.dense) (room.width / CHARACTER_MEASURE).coerceIn(NARROW_COLUMN, CONDENSED) else 1f
    val tracking = if (passage.dense) 0f else style.tracking
    val maximum = style.maximum
    val leading = style.leading * when {
        job.strips -> STRIP_SPACING
        look.selfMarks -> ANNOTATION_SPACING
        else -> 1f
    }

    fun paint(): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = face
        textSize = MEASURE_AT
        textScaleX = width
        letterSpacing = tracking

        if (tracking != 0f) fontFeatureSettings = "'liga' 0, 'clig' 0"
    }
}
