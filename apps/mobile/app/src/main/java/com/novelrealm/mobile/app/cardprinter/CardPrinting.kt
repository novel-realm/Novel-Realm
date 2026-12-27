package com.novelrealm.mobile.app.cardprinter

import android.graphics.Bitmap
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.quotecard.CardMediaRepository
import com.novelrealm.mobile.core.ui.attachment.quote.QuotePrinter
import com.novelrealm.mobile.core.ui.avatar.identity
import com.novelrealm.mobile.feature.quote.forge.ForgeNavigation
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryNavigation
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedNavigation

/**
 * La Forge's printers for the [account] signed in, for the composer and the Fil, which belong to other features:
 * [print] prints a card of the member as they designed it; [printPost] prints the card of a post as its author designed
 * it, from this device for the member's own posts, else from the design the server keeps, else on La Forge's default
 * card; [export] shares and saves a post's card or images as the viewer does.
 */
class CardPrinting(media: CardMediaRepository, val account: String?) {
    val export = GalleryNavigation.PostExport(media, account)
    private val own = ForgeNavigation.sourcePrinter(media, account)
    private val others = ForgeNavigation.sourcePrinter(media, null)

    internal val print: suspend (DraftCard, Int) -> Bitmap? = { draft, width -> own(draft.source, null, width) }

    internal val printQuote: QuotePrinter = { quote, width -> own(CardSource.of(quote), null, width) }

    internal val printMessage: suspend (MessageShareResponse, Boolean, String?, Int) -> Bitmap? =
        { share, mine, signature, width ->
            val printer = if (mine) own else others

            CardSource.of(share)?.let { printer(it, signature, width) }
        }

    val printPost: suspend (SocialPostResponse, Int) -> Bitmap? = { post, width ->
        val printer = if (post.mine) own else others

        CardSource.of(post)?.let { source -> printer(source, post.author.identity.pseudo, width) }
    }
}

/** The activity, which keeps one [CardPrinting] for the member signed in, whichever screen prints. */
interface CardPrintingOwner {
    fun cardPrinting(): CardPrinting
}

/** The printers of the activity, kept by this place of the composition as long as it lives. */
@Composable
internal fun cardPrinting(): CardPrinting {
    val owner = checkNotNull(LocalActivity.current as? CardPrintingOwner)

    return remember(owner) { owner.cardPrinting() }
}

/** The Fil's routes with La Forge's printer of the cards of its posts, and the viewer's share and download. */
@Composable
internal fun FeedNavigation.printingCards(): FeedNavigation {
    val printer = cardPrinting()
    val export = printer.export

    return remember(this, printer) { copy(printCard = printer.printPost, share = export::share, save = export::save) }
}
