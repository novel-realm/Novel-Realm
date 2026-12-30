package com.novelrealm.mobile.core.carddraw.composition.layout

import com.novelrealm.mobile.core.carddraw.picture.analysis.calmPlace
import com.novelrealm.mobile.core.carddraw.press.CardPress.WIDTH
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardSignature

internal const val EDGE = 84f
internal const val PRINT_INSET = 56f
internal const val WINDOW_PAD = 94f
internal const val MOUNT_INSET = 66f
internal const val MAT_EDGE = 44f
internal const val END_HEIGHT = 74f
internal const val TWO_LINES = 122f
internal const val SEAL_HEIGHT = 150f
internal const val BELOW_HEIGHT = 152f
internal const val CLEARANCE = 20f
private const val RULE_SPACE = 44f
private const val STORY_SAFE = 130f
private const val FOOT_FACTOR = .8f
private const val SIGNATURE_GAP = 58f
private const val FRAME_INSET = 118f
private const val ENGRAVED_INSET = 150f
private const val MOUNT_MARGIN = 130f
private const val TOP_GAP = 8f
private const val STRIP_PAD = 26f
private const val STRIP_WIDTH = 850f
private const val STRIP_LEFT = 116f
private const val WINDOW_WIDTH = 740f
private const val WINDOW_LEFT = 176f
private const val HORIZON_LIMIT = .56f
private const val HALF_ENDS = 96f
private const val HALF_TAIL = 60f
private const val HALF_BASELINE = 54f
private const val CAPTION_STEP = 46f
private const val BASELINE_LIFT = 52f
private const val SINGLE_LIFT = 6f

internal class CardRoom(val job: CardJob) {
    val look = job.look
    val height = job.height
    val place = placement()
    val ground = look.ground
    val split = ground.pictured && !ground.full
    val safe = if (job.recipe.ratio == CardRatio.STORY) STORY_SAFE else 0f
    val margin = when (look.frame) {
        CardFrame.ENGRAVED -> ENGRAVED_INSET
        CardFrame.LINE -> FRAME_INSET
        CardFrame.MOUNT -> if (ground.pictured) FRAME_INSET else MOUNT_MARGIN
        CardFrame.NONE -> EDGE
    }

    val padding = when {
        look.decor.window -> WINDOW_PAD
        job.strips -> STRIP_PAD
        else -> 0f
    }

    val column = WIDTH - 2 * margin
    val width = when {
        look.decor.window -> WINDOW_WIDTH
        job.strips -> STRIP_WIDTH
        look.decor == CardDecor.RULE -> column - RULE_SPACE
        else -> column
    }

    val left = when {
        look.decor.window -> WINDOW_LEFT
        job.strips -> STRIP_LEFT
        look.decor == CardDecor.RULE -> margin + RULE_SPACE
        else -> margin
    }

    val ends = job.signature == CardSignature.ENDS && ground != CardGround.BOOK
    val credit = when (job.signature) {
        CardSignature.NONE, CardSignature.UNDER -> 0f
        CardSignature.ENDS -> END_HEIGHT
        CardSignature.SEAL -> SEAL_HEIGHT
        else -> TWO_LINES
    }

    val pinned = when {
        ends -> HALF_ENDS
        credit > 0 -> credit + CLEARANCE
        else -> 0f
    }

    val below = if (job.signature == CardSignature.UNDER) BELOW_HEIGHT else 0f
    val top = margin + TOP_GAP + safe
    val bandTop = if (look.frame == CardFrame.NONE) EDGE else margin + TOP_GAP
    val foot = height - margin - safe * FOOT_FACTOR
    val bottom = foot - if (credit > 0) credit + SIGNATURE_GAP else 0f
    val mount = look.frame == CardFrame.MOUNT && ground.full
    val inset = if (mount) MOUNT_INSET else 0f

    /** How far the paper of a mount covers the card from its edges. */
    val mat = if (look.frame == CardFrame.MOUNT) maxOf(inset, MAT_EDGE) else 0f

    /** How near the borders of the card its words, its signature and its note can come. */
    val edge = maxOf(CLEARANCE, mat)
    val start = if (mount) top + CLEARANCE else top
    val limit = when {
        mount -> bottom - CLEARANCE
        ground == CardGround.HORIZON && place == CardPlace.TOP && !job.page -> height * HORIZON_LIMIT
        else -> bottom
    }

    fun creditBaseline(cut: Float): Float {
        if (ground != CardGround.HALF) return foot - if (ends) SINGLE_LIFT else BASELINE_LIFT

        val tail = if (look.frame == CardFrame.NONE) HALF_TAIL else margin
        val end = if (place == CardPlace.BOTTOM) height - tail - safe / 2 else cut - HALF_BASELINE

        return end - if (ends) 0f else CAPTION_STEP
    }

    private fun placement(): CardPlace = when {
        look.place != CardPlace.AUTO -> look.place
        look.ground.full -> picturePlace()
        look.ground == CardGround.HORIZON || look.ground == CardGround.HALF || look.ground == CardGround.BOOK ->
            CardPlace.TOP
        else -> CardPlace.MIDDLE
    }

    private fun picturePlace(): CardPlace {
        val picture = job.recipe.picture
        val suggested = job.pictures.place

        if (picture.panX == null && picture.panY == null && suggested != CardPlace.AUTO) return suggested

        return calmPlace(job.pictures, picture, height.toInt())
    }
}
