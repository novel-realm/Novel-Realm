package com.novelrealm.mobile.core.data.card.prints.image

import coil3.map.Mapper
import coil3.request.Options
import com.novelrealm.mobile.core.ui.card.picture.CardImage

/** Lets every image of the app load the picture of a card: from the phone that made it, else from its address. */
class CardImageMapper(private val prints: () -> CardPrints) : Mapper<CardImage, Any> {
    override fun map(data: CardImage, options: Options): Any? =
        prints().picture(CardPrint(imageUrl = data.url, local = data.local))
}
