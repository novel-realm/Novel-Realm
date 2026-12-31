package com.novelrealm.mobile.core.carddraw.type.signature

import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint
import android.text.TextUtils
import com.novelrealm.mobile.core.carddraw.composition.layout.CardJob
import com.novelrealm.mobile.core.carddraw.press.CardFonts
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import java.util.Locale

private const val SCALE_FLOOR = .75f
private const val JOIN_GAP = 18f
private const val INLINE_PADDING = 44f
private const val JOIN = " · "

private data class Face(
    val voice: CardVoice,
    val weight: Int,
    val size: Float,
    val tracking: Float,
    val italic: Boolean = false,
)

private data class Pairing(
    val title: Face,
    val detail: Face,
    val step: Float,
    val capitals: Boolean = false,
    val upperDetail: Boolean = false,
)

private val roman = Pairing(Face(CardVoice.ROMAN, 600, 38f, 0f), Face(CardVoice.ROMAN, 430, 34f, 0f, true), 46f)
private val caps = Pairing(
    Face(CardVoice.ELEGANT, 600, 29f, 4f), Face(CardVoice.ELEGANT, 460, 37f, 0f, true), 46f, true,
)

private val plain = Pairing(Face(CardVoice.MODERN, 650, 32f, -.5f), Face(CardVoice.MODERN, 450, 32f, -.5f), 42f)
private val tall = Pairing(Face(CardVoice.POSTER, 400, 40f, 2f), Face(CardVoice.POSTER, 400, 36f, 2f), 44f, true, true)
private val tech = Pairing(Face(CardVoice.SYSTEM, 500, 33f, 0f), Face(CardVoice.SYSTEM, 500, 30f, 0f), 42f)

internal class CreditText(private val parts: List<String>, private val paint: TextPaint) {
    val text = parts.joinToString(JOIN)
    val width = paint.measureText(text)

    fun draw(canvas: Canvas, x: Float, y: Float, color: Int) {
        if (text.isEmpty()) return

        canvas.drawText(text, x, y, Paint(paint).apply { this.color = color })
    }

    fun fitting(available: Float): CreditText {
        if (width <= available) return this

        val smaller = TextPaint(paint).apply { textSize *= maxOf(SCALE_FLOOR, available / width) }
        val labels = parts.toMutableList()
        var room = available - smaller.measureText(JOIN) * (parts.size - 1)

        // Fit short credits first so the longer ones share the remaining room.
        parts.indices.sortedBy { smaller.measureText(parts[it]) }.forEachIndexed { used, index ->
            val share = room.coerceAtLeast(0f) / (parts.size - used)

            labels[index] = TextUtils.ellipsize(parts[index], smaller, share, TextUtils.TruncateAt.END).toString()
            room -= smaller.measureText(labels[index])
        }

        return CreditText(labels, smaller)
    }
}

internal data class Byline(val title: CreditText, val details: CreditText, val step: Float) {
    val gap = if (title.width > 0 && details.width > 0) JOIN_GAP else 0f
    val stripWidth = title.width + details.width + gap + INLINE_PADDING
    val width = maxOf(title.width, details.width)

    fun fit(available: Float, sideBySide: Boolean, strip: Boolean): Byline {
        val usable = if (strip) available - INLINE_PADDING else available

        if (!sideBySide) return Byline(title.fitting(usable), details.fitting(usable), step)

        val total = usable - gap
        val titleRoom = maxOf(total / 2, total - details.width)
        val detailRoom = maxOf(total / 2, total - title.width)

        return Byline(title.fitting(titleRoom), details.fitting(detailRoom), step)
    }
}

internal fun CardJob.byline(voice: CardVoice): Byline {
    val family = when (voice) {
        CardVoice.ELEGANT, CardVoice.EPIC -> caps
        CardVoice.MODERN -> plain
        CardVoice.POSTER -> tall
        CardVoice.SYSTEM -> tech
        else -> roman
    }

    val show = recipe.credits
    val name = if (show.title) subject.title else ""
    val chapter = if (show.chapterTitle) subject.titledChapter else subject.chapter
    val details = listOfNotNull(
        chapter.takeIf { show.chapter },
        subject.author.takeIf { show.author },
        subject.reader.takeIf { show.reader },
    ).filter(String::isNotBlank)

    return Byline(
        family.title.label(pictures.fonts, listOf(name), family.capitals),
        family.detail.label(pictures.fonts, details, family.upperDetail),
        if (name.isEmpty()) 0f else family.step,
    )
}

private fun Face.label(fonts: CardFonts, raw: List<String>, caps: Boolean): CreditText {
    val parts = raw.map { (if (caps) it.uppercase(Locale.ENGLISH) else it).replace('\n', ' ') }
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = fonts.face(voice, weight, italic)
        textSize = size
        letterSpacing = tracking / size
    }

    return CreditText(parts, paint)
}
