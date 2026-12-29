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
import com.novelrealm.mobile.core.data.quotecard.CardRatio
import com.novelrealm.mobile.core.ui.sendto.Recipient
import com.novelrealm.mobile.core.ui.sendto.SendItem
import com.novelrealm.mobile.core.ui.sendto.SendRequest
import com.novelrealm.mobile.core.ui.sendto.SendStart
import kotlinx.serialization.Serializable

@Serializable
internal sealed interface PendingShare {
    @Serializable
    data class Sheet(val request: SendRequest) : PendingShare

    /** The [card] on its way to another app. Its sheet stays open, so that the picture takes shape behind it. */
    @Serializable
    data class Export(val card: DraftCard, val request: SendRequest) : PendingShare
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
    val quoteId get() = (request?.item as? SendItem.Share)?.card?.quoteId

    fun send(item: SendItem) {
        pending = PendingShare.Sheet(SendRequest(item))
    }

    fun share(source: CardSource) {
        val card = source.messageShare() ?: return

        pending = PendingShare.Sheet(SendRequest(SendItem.Share(card), SendStart.Destinations(source.postId)))
    }

    fun choose(person: Recipient?) {
        val current = request?.takeIf { it.start is SendStart.Destinations } ?: return

        val start = person?.let(SendStart::Pick) ?: SendStart.Search

        pending = PendingShare.Sheet(current.copy(start = start))
    }

    fun export(request: SendRequest) {
        val card = request.quote() ?: return

        pending = PendingShare.Export(card, request)
    }

    /** Whether the picture of [card] is still awaited. Its sheet stays open until the other app covers it. */
    fun finish(card: DraftCard): Boolean {
        val export = (pending as? PendingShare.Export)?.takeIf { it.card == card } ?: return false

        pending = PendingShare.Sheet(export.request)

        return true
    }

    fun close() {
        pending = null
    }
}

internal val SendRequest.previewRatio: CardRatio?
    get() = if (start != SendStart.Grid && item is SendItem.Share && item.card.quoteId != null) CardRatio.SQUARE
        else null

internal fun SendRequest.quote(): DraftCard? {
    val card = (item as? SendItem.Share)?.card
    val id = card?.quoteId ?: return null

    return CardSource.of(card)?.let { DraftCard(id, it) }
}

internal val SendingSaver = Saver<Sending, String>(
    save = { sending -> sending.pending?.let { bookRefJson.encodeToString(it) } },
    restore = { Sending(bookRefJson.decodeFromString<PendingShare>(it)) },
)

@Composable
internal fun rememberSending(): Sending = rememberSaveable(saver = SendingSaver) { Sending() }
