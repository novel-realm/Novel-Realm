package com.novelrealm.mobile.core.carddraw.composition.words

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.withSave
import com.novelrealm.mobile.core.carddraw.composition.light.LetterInk
import com.novelrealm.mobile.core.carddraw.decor.Monogram
import com.novelrealm.mobile.core.carddraw.decor.glass
import com.novelrealm.mobile.core.carddraw.decor.relic
import com.novelrealm.mobile.core.carddraw.decor.slab
import com.novelrealm.mobile.core.carddraw.ground.rect
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardContrast.mix
import com.novelrealm.mobile.core.carddraw.press.CardPress.WIDTH
import com.novelrealm.mobile.core.carddraw.press.TypedText
import com.novelrealm.mobile.core.carddraw.stroke.fade
import com.novelrealm.mobile.core.carddraw.stroke.margin
import com.novelrealm.mobile.core.carddraw.stroke.strip
import com.novelrealm.mobile.core.carddraw.type.setting.BodyMeasure
import com.novelrealm.mobile.core.carddraw.type.setting.Haze
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardDecor

private const val STRIP_SEED = 4
private const val PANEL_X = 96f
private const val PANEL_GAP = 84f
private const val SLAB_GAP = 10f
private const val SLAB = 0xFF0D0E13.toInt()
private const val SLAB_DEPTH = .55f
private const val INITIAL_BEARING = .02f
private const val FAINT = .28
private const val RULE_OFFSET = 6f
private const val HAZE_START = 4.6f
private const val HAZE_STEP = 2.6f
private const val MIN_ALPHA = .3f
private const val NEAR_ALPHA = .6f
private const val DEPTH_FADE = .07f
private const val IMAGE_BOOST = 1.15f
private const val VISIBILITY = .02f
private const val SIGMA = .57735f

internal class LetterLayer(private val ink: LetterInk, body: BodyMeasure) {
    private val room = ink.layer.room
    private val text = ink.layer.text
    private val face = body.face
    private val metrics = body.metrics
    private val passage = body.passage
    private val accent = ink.colors.accent
    val marks = Annotations(ink, body)

    fun draw(canvas: Canvas) {
        if (text.lines.isEmpty()) return

        when (room.look.decor) {
            CardDecor.STRIPS -> text.lines.forEachIndexed { index, line ->
                strip(canvas, line.typed(metrics.xHeight), ink.strip, STRIP_SEED + index)
            }
            CardDecor.RELIC, CardDecor.GLASS, CardDecor.INK -> panel(canvas)
            else -> Unit
        }

        marks.draw(canvas)

        if (room.look.decor == CardDecor.RULE) rule(canvas)

        if (text.haze.isNotEmpty()) context(canvas)

        initial(canvas)
        words(canvas)
    }

    private fun panel(canvas: Canvas) {
        val box = CardBox(PANEL_X + text.dx, text.top - PANEL_GAP, WIDTH - PANEL_X + text.dx, text.end + PANEL_GAP)
        val job = room.job

        when (room.look.decor) {
            CardDecor.RELIC -> relic(canvas, box, accent, Monogram(job.subject.title, job.pictures.fonts.relic))
            CardDecor.INK -> {
                val color = if (room.look.accent == CardColor.AUTO) SLAB else mix(accent, Color.BLACK, SLAB_DEPTH)
                slab(canvas, box.copy(left = box.left - SLAB_GAP, right = box.right + SLAB_GAP), color)
            }
            CardDecor.GLASS -> glass(canvas, box, accent)
            else -> Unit
        }
    }

    private fun rule(canvas: Canvas) {
        val first = text.lines.first().typed(metrics.xHeight)
        val last = text.lines.last().typed(metrics.xHeight)
        val range = TypedText(first.xh, first.lh, first.lines + last.lines)

        margin(canvas, range, room.margin + RULE_OFFSET + text.dx, accent)
    }

    private fun context(canvas: Canvas) {
        val paint = face.paint().apply { textSize = text.size }

        canvas.withSave {
            text.page?.let { clipRect(it.rect()) }
            ink.layer.book?.let { clipOutRect(it.rect()) }

            text.haze.forEach { haze ->
                if (haze.opacity > VISIBILITY) blurred(this, haze, paint)
            }
        }
    }

    private fun blurred(canvas: Canvas, haze: Haze, paint: Paint) {
        val opacity = maxOf(MIN_ALPHA, NEAR_ALPHA - DEPTH_FADE * haze.distance) * haze.opacity
        val alpha = if (ink.over) opacity * IMAGE_BOOST else opacity
        val radius = (HAZE_START + HAZE_STEP * haze.distance - .5f) / SIGMA

        paint.color = fade(ink.ink, alpha.toDouble())
        paint.maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)

        haze.line.words.forEach { word ->
            if (word.token.text.isEmpty()) {
                canvas.impression(word, haze.line.y, paint)
            } else {
                canvas.drawText(word.token.text, word.x, haze.line.y, paint)
            }
        }
    }

    private fun initial(canvas: Canvas) {
        val first = metrics.initial ?: return
        val box = text.initial ?: return
        val faint = passage.tokens.firstOrNull()?.let { passage.faint(it.range) } == true
        val paint = face.paint().apply {
            color = if (faint) fade(accent, FAINT) else accent
            textSize = minOf(first.scale * text.size, box.height / metrics.cap)
            letterSpacing = 0f
        }

        canvas.drawText(first.text, box.left - paint.textSize * INITIAL_BEARING, box.bottom, paint)
    }

    private fun words(canvas: Canvas) {
        val paint = face.paint()

        text.lines.forEach { line ->
            paint.textSize = line.size

            line.words.forEach { word ->
                paint.color = if (passage.faint(word.token.range)) fade(ink.ink, FAINT) else marks.color(word)
                canvas.drawText(word.token.text, word.x, line.y, paint)
            }
        }
    }
}
