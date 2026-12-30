package com.novelrealm.mobile.core.carddraw.ground

import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.withSave
import com.novelrealm.mobile.core.carddraw.frame.engraved
import com.novelrealm.mobile.core.carddraw.frame.lineFrame
import com.novelrealm.mobile.core.carddraw.frame.mountEdge
import com.novelrealm.mobile.core.carddraw.matter.FallArea
import com.novelrealm.mobile.core.carddraw.matter.grain
import com.novelrealm.mobile.core.carddraw.matter.rain
import com.novelrealm.mobile.core.carddraw.matter.snow
import com.novelrealm.mobile.core.carddraw.matter.stars
import com.novelrealm.mobile.core.carddraw.matter.texture
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardContrast.mix
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardMatter

private const val SURFACE_OVERLAP = 40f
private const val PLAIN_GRAIN = 1.6f
private const val RAIN = 0xFFE8ECF4.toInt()
private const val PALE_SNOW = .3f
private const val PERCENT = 100f

internal fun GroundLayer.finish(canvas: Canvas, color: Int) {
    if (room.mount) return

    when (room.look.frame) {
        CardFrame.NONE -> Unit
        CardFrame.LINE -> lineFrame(canvas, frame, color, room.job.tile)
        CardFrame.ENGRAVED -> engraved(canvas, frame, color)
        CardFrame.MOUNT -> mountEdge(canvas, room.height, color)
    }
}

internal fun GroundLayer.matter(canvas: Canvas) {
    val strength = room.look.matterStrength / PERCENT
    val light = tone.dark || room.ground.pictured
    val left = text.lines.firstOrNull()?.left ?: text.left
    val keep = CardBox(left, text.top, left + room.width, text.end)
    val fall = FallArea(keep, room.height)

    when (room.look.matter) {
        CardMatter.PAPER, CardMatter.CLOTH -> surface(canvas, strength)
        CardMatter.STARS -> stars(canvas, strength, fall)
        CardMatter.RAIN -> rain(canvas, if (light) RAIN else tone.palette.dark, strength, fall)
        CardMatter.SNOW -> {
            val ink = if (light) Color.WHITE else mix(tone.palette.key, Color.WHITE, PALE_SNOW)
            snow(canvas, ink, strength, fall)
        }
        CardMatter.SMOOTH -> if (room.ground == CardGround.PLAIN) grain(canvas, PLAIN_GRAIN)
    }
}

private fun GroundLayer.surface(canvas: Canvas, strength: Float) = canvas.withSave {
    if (room.split) {
        val mask = if (room.ground == CardGround.FADE) area.copy(bottom = text.cut + SURFACE_OVERLAP) else area
        clipOutRect(mask.rect())
    }

    texture(canvas, room.look.matter, strength)
}
