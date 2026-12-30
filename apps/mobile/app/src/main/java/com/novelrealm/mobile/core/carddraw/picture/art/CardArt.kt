package com.novelrealm.mobile.core.carddraw.picture.art

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.novelrealm.mobile.core.carddraw.picture.analysis.bareCover
import com.novelrealm.mobile.core.carddraw.picture.analysis.sample
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.carddraw.picture.palette.picturePalette
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.passage.CardPassage

/** Prepare a picture on the drawing worker, once per source change. The sheet borrows the caller's bitmap. */
class CardArt(private val assets: AssetManager) {
    val fonts = ForgeFonts(assets)

    fun pictures(picture: CardPicture, passage: CardPassage, cover: Bitmap?, photo: Bitmap?): CardPictures {
        val fallback = Painting.resolve(null, passage.novelId)

        fun novelPalette() = cover?.let { picturePalette(it.sample()) } ?: fallback.palette

        return when {
            picture.source == PictureSource.PAINTING ->
                painting(Painting.resolve(picture.painting, passage.novelId), novelPalette())
            picture.source == PictureSource.PHOTO && photo != null -> photo(photo, novelPalette())
            else -> cover?.let(::cover) ?: painting(fallback)
        }
    }

    fun painting(painting: Painting, novel: CardPalette = painting.palette): CardPictures {
        val bitmap = assets.open(painting.asset).use { BitmapFactory.decodeStream(it) }

        return CardPictures(bitmap, painting.palette, fonts, novel, place = painting.place)
    }

    fun cover(bitmap: Bitmap): CardPictures {
        val sample = bitmap.sample()

        return CardPictures(bitmap, picturePalette(sample), fonts, bare = bareCover(sample))
    }

    fun photo(bitmap: Bitmap, novel: CardPalette): CardPictures =
        CardPictures(bitmap, picturePalette(bitmap.sample()), fonts, novel)
}
