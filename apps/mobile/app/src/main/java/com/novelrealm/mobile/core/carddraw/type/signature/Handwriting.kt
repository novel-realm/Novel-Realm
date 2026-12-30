package com.novelrealm.mobile.core.carddraw.type.signature

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import com.novelrealm.mobile.core.carddraw.composition.light.LetterInk
import com.novelrealm.mobile.core.carddraw.composition.light.LightMap
import com.novelrealm.mobile.core.carddraw.decor.hook
import com.novelrealm.mobile.core.carddraw.decor.note
import com.novelrealm.mobile.core.carddraw.decor.noteBounds
import com.novelrealm.mobile.core.carddraw.picture.font.glyphs
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardPress.WIDTH
import com.novelrealm.mobile.core.carddraw.press.TypedText
import com.novelrealm.mobile.core.data.card.recipe.CardVoice

private const val LETTER_SIZE = 82f
private const val REGULAR = 400
private const val BELOW = 60f
private const val ABOVE = 90f
private const val MINIMUM = 130f
private const val OFFSET = 10f
private const val MAXIMUM = 230f
private const val FILL = .72f
private const val TOP = 150f
private const val HIT = 20f
private const val LINE_INK = 0xFF16130F.toInt()
private const val BRIGHT = .3
private const val DIM = .12
private const val SHADOW = 0x99000000.toInt()
private const val BLUR = 16f
private const val HOOK_INSET = 30f
private const val HOOK_START = .22f
private const val HOOK_TOP = 72f
private const val HOOK_GUIDE = .3f
private const val HOOK_GAP = .95f

internal class Handwriting(
    ink: LetterInk,
    light: LightMap,
    private val mark: TypedText?,
    private val signature: NoteBand?,
) {
    private val room = ink.layer.room
    private val body = ink.layer.text
    private val words = CardVoice.HANDWRITTEN.glyphs(room.job.recipe.credits.note)
    private val face = room.job.pictures.fonts.face(CardVoice.HANDWRITTEN, REGULAR, false)
    private val start = body.end + BELOW
    private val space = room.foot - room.credit - start
    private val low = space > MINIMUM
    private val preferred = if (low) start + minOf(MAXIMUM, space * FILL) else maxOf(TOP + room.safe, body.top - ABOVE)
    private val measure = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = face
        textSize = LETTER_SIZE
    }

    private val intended = noteBounds(words, measure)
    private val obstacles = buildList {
        add(NoteBand(body.top - room.padding, body.bounds.bottom + room.padding))
        signature?.let { add(it) }
        ink.layer.book?.let { add(NoteBand(it.top, it.bottom)) }
    }

    private val gap = freeSpace()
    private val fitted = fit()
    private val width = if ('\n' in words) fitted.right else measure.measureText(words)
    private val x = maxOf(room.margin, WIDTH - room.margin - width - OFFSET)
    private val y = gap.baseline(preferred, NoteBand(fitted.top, fitted.bottom))
    private val under = light.under(CardBox(x, y - BELOW, x + width, y + HIT))
    private val pictured = room.ground.pictured

    // White keeps its shadow on a light picture. Dark ink has nothing to hold it where a part of the picture is dark.
    private val dark = under.middle > BRIGHT && under.quarter > DIM
    private val color = when {
        !pictured -> ink.colors.line
        dark -> LINE_INK
        else -> Color.WHITE
    }

    private fun freeSpace(): NoteBand {
        val page = NoteBand(room.edge, room.height - room.edge)

        return page.place(preferred, NoteBand(intended.top, intended.bottom), obstacles)
    }

    private fun fit(): RectF {
        val scale = minOf(room.column / intended.width(), gap.height / intended.height())

        if (scale >= 1f) return intended

        measure.textSize *= scale

        return noteBounds(words, measure)
    }

    fun draw(canvas: Canvas) {
        val paint = Paint(measure).apply { color = this@Handwriting.color }

        if (pictured && !dark && under.middle > DIM) {
            paint.setShadowLayer(BLUR * canvas.width / WIDTH, 0f, 0f, SHADOW)
        }

        note(canvas, words, PointF(x, y), paint)

        val clear = signature == null || signature.top >= y || signature.bottom <= body.top

        if (clear && !pictured && y - body.end > MINIMUM) mark?.let { connect(canvas, it) }
    }

    private fun connect(canvas: Canvas, text: TypedText) {
        val run = text.lines.first().runs.first()
        val target = minOf(run.x1 - HOOK_INSET, maxOf(run.x0 + HOOK_INSET, x + width * HOOK_GUIDE))
        val from = PointF(x + width * HOOK_START, y - HOOK_TOP)
        val to = PointF(target, body.end + text.xh * HOOK_GAP)

        hook(canvas, from, to, color)
    }
}

internal fun LetterInk.handwriting(light: LightMap, mark: TypedText?, signature: NoteBand?): Handwriting? {
    if (!layer.room.job.hasNote) return null

    return Handwriting(this, light, mark, signature)
}
