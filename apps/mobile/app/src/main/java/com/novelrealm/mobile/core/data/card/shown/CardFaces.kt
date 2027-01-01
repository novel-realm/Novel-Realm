package com.novelrealm.mobile.core.data.card.shown

import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.carddraw.picture.art.Painting
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.language.writtenIn
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.ui.activity.PostDisplay
import com.novelrealm.mobile.core.ui.card.picture.CardFace
import com.novelrealm.mobile.core.ui.card.picture.CardImage
import com.novelrealm.mobile.core.ui.novel.coverData

/** What the composables of a card draw of it. */
val CardSource.face: CardFace get() = passage.face(print?.image, excerpt.orEmpty())

/** A thumbnail uses the same passage as the viewer, without decoding a recipe just to show its print. */
internal fun SocialPostResponse.asArticle(): PostDisplay {
    val card = CardPassage.from(this)?.face(content?.print?.let { CardImage(it.imageUrl, null, it.width, it.height) })

    return PostDisplay(this, card)
}

private fun CardPassage.face(image: CardImage?, spokenWords: String = original) =
    CardFace(original, novel, sourceNumber, cover, image, novelId, chapterTitle, novelRef?.writtenIn, spokenWords)

private val CardPrint.image get() = CardImage(imageUrl, local, width, height)

/** What stands behind a card: the picture its look is drawn on, else the card itself. */
val CardSource.groundPicture: Any? get() {
    val recipe = if (print == null) CardRecipe.Plain else print.recipe

    if (recipe == null || !recipe.look.ground.pictured) return print?.image

    return when (recipe.picture.source) {
        PictureSource.PAINTING -> Painting.resolve(recipe.picture.painting, passage.novelId).assetUri
        PictureSource.PHOTO -> print?.image
        PictureSource.COVER -> coverData(passage.cover) ?: Painting.resolve(null, passage.novelId).assetUri
    }
}

private val Painting.assetUri get() = "file:///android_asset/$asset"
