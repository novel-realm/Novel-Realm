package com.novelrealm.mobile.core.data.card.prints.media

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.core.carddraw.picture.art.CardArt
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.atomicWrite
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.core.network.safeApiCall
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class CardRenderer(
    private val disk: CardDisk,
    private val media: CardMediaRepository,
    private val photos: CardPhotos,
    private val reader: () -> String?,
) {
    private val art by lazy { CardArt(media.resources.assets) }

    fun subject(passage: CardPassage) = CardSubject.from(passage, reader(), media.resources)

    suspend fun pictures(passage: CardPassage, draft: CardDraft): CardPictures? = withContext(disk.io) {
        if (!disk.active) return@withContext null

        val picture = draft.recipe.picture
        val photo = if (picture.source == PictureSource.PHOTO) {
            val source = draft.photo?.let { photos.get(it) } ?: return@withContext null

            media.image(source) ?: return@withContext null
        } else null

        val cover = resolveImageUrl(passage.cover)?.let { media.image(it) }

        if (disk.active) art.pictures(picture, passage, cover, photo) else null
    }

    suspend fun print(passage: CardPassage, draft: CardDraft) = safeApiCall { render(passage, draft) }

    private suspend fun render(passage: CardPassage, draft: CardDraft): CardPrint = withContext(disk.io) {
        val source = pictures(passage, draft) ?: throw IOException("Missing card picture")
        val recipe = draft.recipe
        val photo = draft.photo?.takeIf { recipe.picture.source == PictureSource.PHOTO }
        val key = UUID.randomUUID().toString()
        val print = CardPrint(recipe = recipe, photo = photo, local = key)

        printing.withLock {
            val sheet = CardPress.compose(recipe, subject(passage), source)
            val bitmap = createBitmap(print.width, print.height)

            try {
                sheet.draw(Canvas(bitmap))
                write(key, bitmap)
            } finally {
                bitmap.recycle()
            }
        }

        print
    }

    private suspend fun write(key: String, bitmap: Bitmap) {
        disk.access {
            image(key).atomicWrite(bitmap::writeJpeg)
        } ?: throw IOException("Cannot save picture")
    }

    private companion object {
        val printing = Mutex()
    }
}
