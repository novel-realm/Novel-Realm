package com.novelrealm.mobile.core.carddraw.type.signature

import android.graphics.Canvas
import android.graphics.PointF
import com.novelrealm.mobile.core.carddraw.composition.light.LetterInk
import com.novelrealm.mobile.core.carddraw.composition.light.LightMap
import com.novelrealm.mobile.core.carddraw.composition.light.STRIP_PAPER
import com.novelrealm.mobile.core.carddraw.decor.Monogram
import com.novelrealm.mobile.core.carddraw.decor.SealPress
import com.novelrealm.mobile.core.carddraw.decor.SealRed
import com.novelrealm.mobile.core.carddraw.decor.stamp
import com.novelrealm.mobile.core.carddraw.press.CardContrast.stripInk
import com.novelrealm.mobile.core.carddraw.stroke.fade
import com.novelrealm.mobile.core.carddraw.stroke.fill
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardSignature
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import com.novelrealm.mobile.core.designsystem.tonal.contrastRatio
import com.novelrealm.mobile.core.designsystem.tonal.luminanceOf

private const val SECONDARY = .76
private const val SIDE = .74
private const val STRIP_CAPTION = .75
private const val STRIP_TOP = 8f
private const val STRIP_FOOT = 54f
private const val STRIP_INSET = 22f
private const val STRIP_BASELINE = 34f
private const val SEAL_CONTRAST = 1.5

internal class Signature(private val ink: LetterInk, voice: CardVoice, map: LightMap) {
    private val room = ink.layer.room
    private val job = room.job
    private val place = SignaturePlace(ink.layer, job.byline(voice))
    private val light = SignatureLight(place, ink, map)
    private val lost = place.sealed && contrastRatio(map.under(place.seal).middle, luminanceOf(SealRed)) < SEAL_CONTRAST
    private val label = place.label
    private val hidden = label.width == 0f && !place.sealed
    val box = place.box.takeUnless { hidden }

    val occupied: NoteBand? get() = when {
        hidden -> null
        place.sealed -> NoteBand(minOf(place.box.top, place.seal.top), maxOf(place.box.bottom, place.seal.bottom))
        else -> NoteBand(place.box.top, place.box.bottom)
    }

    fun draw(canvas: Canvas, whole: Boolean) {
        if (hidden) return

        light.draw(canvas)

        when {
            place.strip -> strip(canvas)
            room.ends -> ends(canvas)
            else -> stacked(canvas)
        }

        if (place.sealed) {
            val origin = PointF(place.seal.left, place.seal.top)
            val monogram = Monogram(job.subject.title, job.pictures.fonts.seal)
            stamp(canvas, origin, monogram, press(whole))
        }
    }

    private fun press(whole: Boolean): SealPress = when {
        lost -> SealPress.PALE
        whole && !ink.layer.tone.dark && !place.sealPictured -> SealPress.SOAKED
        else -> SealPress.LAID
    }

    private fun strip(canvas: Canvas) {
        val left = place.x + STRIP_INSET
        val paper = if (room.look.accent == CardColor.AUTO) STRIP_PAPER else ink.colors.accent
        val color = stripInk(paper)
        val x = place.x
        val y = place.y
        val baseline = y + STRIP_BASELINE

        canvas.drawRect(x, y - STRIP_TOP, x + label.stripWidth, y + STRIP_FOOT, fill(paper))
        label.title.draw(canvas, left, baseline, color)
        label.details.draw(canvas, left + label.title.width + label.gap, baseline, fade(color, STRIP_CAPTION))
    }

    private fun ends(canvas: Canvas) {
        val right = place.x + room.column

        label.title.draw(canvas, place.x, place.y, light.color)
        label.details.draw(canvas, right - label.details.width, place.y, fade(light.color, SIDE))
    }

    private fun stacked(canvas: Canvas) {
        val x = place.start(label.details.width)

        label.title.draw(canvas, place.start(label.title.width), place.y, light.color)
        label.details.draw(canvas, x, place.y + label.step, fade(light.color, SECONDARY))
    }
}

internal fun LetterInk.signature(voice: CardVoice, map: LightMap): Signature? =
    if (layer.room.job.signature == CardSignature.NONE) null else Signature(this, voice, map)
