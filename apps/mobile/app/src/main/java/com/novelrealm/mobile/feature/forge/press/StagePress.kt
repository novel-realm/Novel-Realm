package com.novelrealm.mobile.feature.forge.press

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.carddraw.press.CardPart
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.CardSheet
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.image.CardPrints
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val PICTURES = 2

/** A drawing of the card: its measures, its picture and the [image] made of them for [recipe]. */
@Immutable
internal data class PressedCard(
    val recipe: CardRecipe,
    val sheet: CardSheet,
    val pictures: CardPictures,
    val image: ImageBitmap,
)

/** The part of the card a finger moves, over the rest of it. */
@Immutable
internal data class LiftedCard(val part: ImageBitmap, val rest: ImageBitmap)

/**
 * What the editor draws of one passage, its pictures kept from one drawing to the next. All of it stays on the [worker]
 * from end to end: the main thread, busy with the screen that opens, would hold back every step that goes through it.
 */
internal class StagePress(
    private val prints: CardPrints,
    private val passage: CardPassage,
    val worker: CoroutineDispatcher = Dispatchers.Default,
) {
    private val loading = Mutex()
    private val shelf = LruCache<CardDraft, CardPictures>(PICTURES)

    /** Null when the photo of the card cannot be read. */
    suspend fun press(draft: CardDraft, mode: CardMode, width: Int): PressedCard? = withContext(worker) {
        val pictures = pictures(draft) ?: return@withContext null

        prepare {
            val sheet = CardPress.compose(draft.recipe, prints.subject(passage), pictures, mode)

            PressedCard(draft.recipe, sheet, pictures, sheet.image(draft.recipe, width) { sheet.draw(it) })
        }
    }

    /** The picture that is kept of a saved card, as it was drawn. */
    suspend fun kept(print: CardPrint): ImageBitmap? = withContext(worker) {
        prints.bitmap(print, previewWidth = QUICK_WIDTH)?.also { it.prepareToDraw() }?.asImageBitmap()
    }

    suspend fun <T> prepare(block: () -> T): T = prints.prepare(block)

    private suspend fun pictures(draft: CardDraft): CardPictures? = loading.withLock {
        val key = draft.pictureOnly()

        shelf[key] ?: prints.pictures(passage, key)?.also { shelf.put(key, it) }
    }

    private fun CardDraft.pictureOnly(): CardDraft {
        val picture = CardPicture(recipe.picture.source, recipe.picture.painting)

        return CardDraft(CardRecipe(picture = picture), photo)
    }
}

internal fun PressedCard.lift(part: CardPart): LiftedCard {
    val width = minOf(image.width, QUICK_WIDTH)
    val others = CardPart.entries - CardPart.WHOLE - part

    return LiftedCard(
        part = sheet.image(recipe, width) { sheet.draw(it, part) },
        rest = sheet.image(recipe, width) { canvas -> others.forEach { sheet.draw(canvas, it) } },
    )
}

private inline fun CardSheet.image(recipe: CardRecipe, width: Int, draw: (Canvas) -> Unit): ImageBitmap {
    val height = (width * recipe.ratio.height / CardPress.WIDTH).roundToInt()
    val bitmap: Bitmap = createBitmap(width, height)

    draw(Canvas(bitmap))
    bitmap.prepareToDraw()

    return bitmap.asImageBitmap()
}
