package com.novelrealm.mobile.feature.messages.sharing

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerLine
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.activity.CompactPost
import com.novelrealm.mobile.core.ui.activity.PostMediaActions
import com.novelrealm.mobile.core.ui.activity.PrintedQuoteCard
import com.novelrealm.mobile.core.ui.activity.articleBook
import com.novelrealm.mobile.core.ui.bookcard.BookBackdrop
import com.novelrealm.mobile.core.ui.bookcard.BookHeading
import com.novelrealm.mobile.core.ui.bookcard.BookPlacement
import com.novelrealm.mobile.core.ui.bookcard.BookSurface
import com.novelrealm.mobile.core.ui.bookcard.heading
import com.novelrealm.mobile.core.ui.sendto.SendItem

@Immutable
internal data class CardDisplay(
    val cards: MessageCardNavigation,
    val mine: Boolean = true,
    val signature: String? = null,
    val veil: NrVeilReason? = null,
    val reveal: (() -> Unit)? = null,
)

@Composable
internal fun MessageAttachment(item: SendItem, display: CardDisplay, modifier: Modifier = Modifier) {
    val frame = modifier.fillMaxWidth().clip(NrShape.large)
    val share = (item as? SendItem.Share)?.card
    val post = (item as? SendItem.Post)?.post
    val words = share?.quoteText

    if (display.veil == null && share != null && !words.isNullOrBlank()) {
        key(share, display.mine, display.signature) {
            val media = PostMediaActions(null, card = { width ->
                display.cards.printQuote(share, display.mine, display.signature, width)
            })

            PrintedQuoteCard(words, display.cards.previewRatio ?: share.card?.design?.ratio, media, frame)
        }

        return
    }

    val cover = share?.coverUrl ?: post?.post?.articleBook(display.veil)?.coverImageUrl
    val ring = MaterialTheme.colorScheme.onSurface.copy(alpha = CARD_OUTLINE)

    BookBackdrop(cover, BookSurface.Message, frame.border(NrLayout.hairline, ring, NrShape.large)) {
        Column(Modifier.fillMaxWidth().padding(NrSpace.md)) {
            if (share != null) SharedHeading(share, display)

            if (post != null) SharedPost(post, display)

            if (display.veil != null && display.reveal != null) {
                NrSpoilerLine(display.veil, display.reveal, Modifier.padding(top = NrSpace.sm))
            }
        }
    }
}

@Composable
private fun SharedHeading(share: MessageShareResponse, display: CardDisplay) {
    val book = share.heading(display.veil)
    val library = if (book.chapter == null) display.cards.library(CommunityNovel(share.novelId, share.novelRef))
        else null

    BookHeading(book, BookPlacement.Message(library))
}

@Composable
private fun SharedPost(shared: MessagePostResponse, display: CardDisplay) {
    val post = shared.post?.takeIf { shared.available }

    if (post == null) {
        NrText(NrTextRole.Secondary, stringResource(R.string.messages_share_post_unavailable_message),
            options = NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant, fontStyle = FontStyle.Italic))

        return
    }

    val media = PostMediaActions(null, card = { width -> display.cards.printPost(post, width) })
    val library = post.book?.let { display.cards.library(CommunityNovel(it.novelId, it.novelRef)) }

    CompactPost(post, media, library, display.veil)
}

private const val CARD_OUTLINE = 0.10f
