package com.novelrealm.mobile.core.data.card.shown

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.core.carddraw.picture.art.CardArt
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.ui.card.picture.CardFace
import com.novelrealm.mobile.core.ui.card.picture.PlainCard
import com.novelrealm.mobile.core.ui.novel.coverData
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** The cover lies under a blur: a small one gives the same card, much sooner. */
private const val COVER_SIDE = 480

/** Draws the card of a quote that has none, [CardRecipe.Plain], for the lists, for its screen and for other apps. */
class PlainCards(private val media: CardMediaRepository, private val worker: CoroutineDispatcher) {
    private val art by lazy { CardArt(media.resources.assets) }

    /**
     * The [card] in the format closest to its place, [width] pixels wide. Null when the cover of the novel cannot be
     * read now; without a cover, one of the paintings of the app stands behind the words.
     */
    suspend fun draw(card: PlainCard, width: Int): Bitmap? {
        val face = card.face
        val cover = coverData(face.cover)?.let { media.image(it, enlarge = false, COVER_SIDE) ?: return null }
        val shape = CardRatio.entries.minBy { abs(CardPress.WIDTH / it.height - card.ratio) }
        val recipe = CardRecipe.Plain.copy(ratio = shape)

        return withContext(worker) {
            val passage = face.passage()
            val subject = CardSubject.from(passage, reader = null, media.resources)
            val sheet = CardPress.compose(recipe, subject.copy(language = face.language ?: subject.language),
                art.pictures(recipe.picture, passage, cover, photo = null))

            createBitmap(width, (width * shape.height / CardPress.WIDTH).roundToInt()).also { sheet.draw(Canvas(it)) }
        }
    }
}

private fun CardFace.passage() = CardPassage(words, novelId, novel, cover, chapter = 0, chapterTitle,
    sourceNumber = chapter)
