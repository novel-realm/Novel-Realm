package com.novelrealm.mobile.app.sendto

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.card.shown.CardOrigin
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.ui.sendto.Recipient
import com.novelrealm.mobile.core.data.sendto.SendItem
import com.novelrealm.mobile.core.data.sendto.SendRequest
import com.novelrealm.mobile.core.data.sendto.SendStart
import kotlinx.serialization.Serializable

@Serializable
internal sealed interface PendingShare {
    @Serializable
    data class Sheet(val request: SendRequest) : PendingShare

    /** The sheet stays open while the picture takes shape behind it. */
    @Serializable
    data class Export(val card: CardSource, val request: SendRequest) : PendingShare
}

@Stable
internal class Sending(initial: PendingShare? = null) {
    var pending by mutableStateOf(initial)
        private set

    val request get() = when (val current = pending) {
        is PendingShare.Sheet -> current.request
        is PendingShare.Export -> current.request
        null -> null
    }

    val printing get() = (pending as? PendingShare.Export)?.card
    val quoteId get() = request?.quote()?.quoteId

    fun send(item: SendItem) {
        pending = PendingShare.Sheet(SendRequest(item))
    }

    /** A quote of the member's own: their friends, the Fil and the other apps. */
    fun share(source: CardSource) {
        val item = SendItem.quote(source) ?: return

        pending = PendingShare.Sheet(SendRequest(item, SendStart.Destinations(source.postId)))
    }

    /** A post or a message can supply the print even after the private quote is gone. */
    fun share(card: ShownCard) {
        val origin = card.origin

        when {
            origin is CardOrigin.Post -> pending = PendingShare.Sheet(
                SendRequest(SendItem.card(origin.id, card.source), SendStart.Destinations(origin.id)))
            origin is CardOrigin.Message && !card.shareable -> pending = PendingShare.Sheet(
                SendRequest(SendItem.message(origin.messageId, card.source), SendStart.Destinations()))
            else -> share(card.source)
        }
    }

    fun choose(person: Recipient?) {
        val current = request?.takeIf { it.start is SendStart.Destinations } ?: return

        val start = person?.let(SendStart::Pick) ?: SendStart.Search

        pending = PendingShare.Sheet(current.copy(start = start))
    }

    fun export(request: SendRequest) {
        val card = request.item.picture ?: return

        pending = PendingShare.Export(card, request)
    }

    /** Whether the picture of [card] is still awaited. Its sheet stays open until the other app covers it. */
    fun finish(card: CardSource): Boolean {
        val export = (pending as? PendingShare.Export)?.takeIf { it.card == card } ?: return false

        pending = PendingShare.Sheet(export.request)

        return true
    }

    fun close() {
        pending = null
    }
}

internal fun SendRequest.quote(): DraftCard? {
    val source = (item as? SendItem.Share)?.takeIf { it.quoteMessageId == null && it.card.quotePostId == null }
        ?.picture ?: return null

    return source.quoteId?.let { DraftCard(it, source) }
}

internal val SendingSaver = Saver<Sending, String>(
    save = { sending -> sending.pending?.let { bookRefJson.encodeToString(it) } },
    restore = { Sending(bookRefJson.decodeFromString<PendingShare>(it)) },
)

@Composable
internal fun rememberSending(): Sending = rememberSaveable(saver = SendingSaver) { Sending() }
