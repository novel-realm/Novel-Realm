package com.novelrealm.mobile.core.data.cardprint.export

import android.content.Intent
import android.net.Uri
import androidx.core.graphics.toColorInt
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.cardprint.artwork.BackdropCache
import com.novelrealm.mobile.core.data.cardprint.composition.CardWording
import com.novelrealm.mobile.core.data.cardprint.drafting.SceneSet
import com.novelrealm.mobile.core.data.cardprint.drafting.SceneText
import com.novelrealm.mobile.core.data.quotecard.CardMediaRepository
import com.novelrealm.mobile.core.data.quotecard.CardShipment
import com.novelrealm.mobile.core.data.quotecard.PictureSource
import com.novelrealm.mobile.core.data.quotecard.QuoteCard

internal const val INSTAGRAM = "com.instagram.android"

/** The card as files: every page at the card's full size, written, copied or sent through the media repository. */
internal class CardExporter(private val media: CardMediaRepository, private val scenes: SceneSet) {
    private val blurs = BackdropCache()

    suspend fun story(card: QuoteCard, text: SceneText): Intent {
        val story = media.prepare {
            val scene = scenes.build(card, text, 0)
            val pictures = scenes.pictures
            val picture = pictures.photo.takeIf { card.picture.source == PictureSource.PHOTO } ?: pictures.cover
            val parts = StoryParts(scenes.pages(card, text).first(), picture.takeIf { scene.frame.template.hasPicture },
                scene.backdrop.tone.top, scenes.catalogue.colors.night.toColorInt())
            StoryWrap.wrap(parts, blurs)
        }

        return media.share(
            CardShipment(listOf(story), text.passage.chapter, caption(card, text, scenes.wording), INSTAGRAM))
    }

    suspend fun gallery(card: QuoteCard, text: SceneText, document: Uri?) =
        media.save(media.prepare { scenes.pages(card, text) }, text.passage.chapter, document)

    suspend fun copy(card: QuoteCard, text: SceneText, page: Int) {
        val bitmap = media.prepare { scenes.pages(card, text) }.let { it[page.coerceIn(0, it.lastIndex)] }

        media.copy(bitmap, text.passage.chapter)
    }

    suspend fun more(card: QuoteCard, text: SceneText): Intent {
        val pages = media.prepare { scenes.pages(card, text) }

        return media.share(CardShipment(pages, text.passage.chapter, caption(card, text, scenes.wording)))
    }

    companion object {
        /** « text » — novel, chapitre N: the words that travel beside the image, and its description. */
        fun caption(card: QuoteCard, text: SceneText, wording: CardWording): String {
            val words = wording.words(text.passage, card, null)

            return wording.text(R.string.ui_card_share_caption, words.body, text.passage.reference)
        }
    }
}
