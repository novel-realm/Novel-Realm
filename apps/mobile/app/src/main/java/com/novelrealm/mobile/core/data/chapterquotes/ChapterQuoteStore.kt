package com.novelrealm.mobile.core.data.chapterquotes

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.client.model.ChapterQuoteResponse
import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.client.model.QuoteCardResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.core.database.Chapter_quoteQueries
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

/** The member's quotes in the chapters opened on this phone. Each value of [reads] asks the server for them again. */
class ChapterQuoteStore(
    private val handler: DatabaseHandler,
    private val member: () -> Long?,
    private val json: Json,
    private val reads: Flow<Any>,
) {
    private class Removals(val ids: List<Long>)
    private class Snapshot(val rows: List<ChapterQuoteResponse>, val removals: Removals)

    private val writes = Mutex()
    private val deleting = MutableStateFlow(Removals(emptyList()))
    private var revision = 0L

    internal val owner: ProfileKey.Account? get() = member()?.let(ProfileKey::Account)

    internal fun <T : Any> observe(
        chapterId: Long,
        fetch: suspend () -> ApiResult<List<ChapterQuoteResponse>>,
        onRemoved: suspend (Long) -> Unit,
        prepare: suspend (List<ChapterQuoteResponse>) -> T,
    ): Flow<T> {
        val started = owner

        return channelFlow<Snapshot> {
            handler.onProfileOpen { profile ->
                if (profile == started && profile == owner) follow(chapterId, profile, fetch, onRemoved)
            }
        }.flowOn(handler.io).mapNotNull { snapshot ->
            // Placing quotes on the text can outlast a deletion. Its final cache read supersedes every earlier batch.
            if (snapshot.removals !== deleting.value) return@mapNotNull null

            prepare(snapshot.rows).takeIf { snapshot.removals === deleting.value && started == owner }
        }.distinctUntilChanged()
    }

    private suspend fun ProducerScope<Snapshot>.follow(
        chapterId: Long,
        profile: ProfileKey,
        fetch: suspend () -> ApiResult<List<ChapterQuoteResponse>>,
        onRemoved: suspend (Long) -> Unit,
    ): Nothing = coroutineScope {
        launch {
            reads.collectLatest {
                if (profile == owner) refresh(chapterId, profile, fetch, onRemoved)
            }
        }

        // Read again when a deletion ends so releasing its id never exposes a snapshot from before the commit.
        deleting.collectLatest { hidden ->
            handler.subscribeToList { chapter_quoteQueries.inChapter(chapterId) }.collect { rows ->
                if (profile == owner) {
                    val visible = rows.mapNotNull(::decode).filterNot { it.quote.id in hidden.ids }

                    send(Snapshot(visible, hidden))
                }
            }
        }
    }

    // A GET started before an edit or a second reader's refresh can bring back a deletion or forget a creation.
    private suspend fun refresh(
        chapterId: Long,
        profile: ProfileKey,
        fetch: suspend () -> ApiResult<List<ChapterQuoteResponse>>,
        onRemoved: suspend (Long) -> Unit,
    ) {
        do {
            val started = writes.withLock { revision }
            val quotes = fetch().dataOrNull() ?: return

            if (profile != owner) return

            val removed = writes.withLock {
                if (revision != started) return@withLock null

                val missing = handler.write { database.chapter_quoteQueries.replaceChapter(chapterId, quotes) }

                revision++
                missing
            }

            if (profile == owner) removed?.forEach { onRemoved(it) }
        } while (removed == null)
    }

    private suspend fun Chapter_quoteQueries.replaceChapter(
        chapterId: Long,
        quotes: List<ChapterQuoteResponse>,
    ): Set<Long> {
        val previous = idsInChapter(chapterId).awaitAsList().toMutableSet()

        clearChapter(chapterId)
        quotes.forEach {
            previous.remove(it.quote.id)
            keep(it)
        }

        return previous
    }

    internal suspend fun created(owner: ProfileKey.Account?, request: CreateQuoteRequest, quote: QuoteResponse) {
        val hash = request.textHash ?: return

        edit(owner) {
            keep(ChapterQuoteResponse(quote = quote, blockIndex = request.blockIndex, startOffset = request.startOffset,
                endOffset = request.endOffset, endBlockIndex = request.endBlockIndex, textHash = hash,
                prevHash = request.prevHash, nextHash = request.nextHash, rangeHash = request.rangeHash))
        }
    }

    internal suspend fun removed(owner: ProfileKey.Account?, id: Long) = edit(owner) { remove(id) }

    internal suspend fun <T> whileRemoving(id: Long, send: suspend () -> T): T {
        deleting.update { Removals(it.ids + id) }

        return try {
            send()
        } finally {
            deleting.update { Removals(it.ids - id) }
        }
    }

    internal suspend fun savedCard(owner: ProfileKey.Account?, id: Long, card: QuoteCardResponse) = edit(owner) {
        val kept = byId(id).awaitAsOneOrNull()?.body?.let(::decode) ?: return@edit

        keep(kept.copy(quote = kept.quote.copy(card = card)))
    }

    private suspend fun edit(started: ProfileKey.Account?, change: suspend Chapter_quoteQueries.() -> Unit) {
        if (started == null || started != owner) return

        handler.onProfileOpen { profile ->
            if (profile != started) return@onProfileOpen

            writes.withLock {
                revision++
                handler.write { database.chapter_quoteQueries.change() }
            }
        }
    }

    private suspend fun Chapter_quoteQueries.keep(row: ChapterQuoteResponse) {
        keep(row.quote.id, row.quote.chapterId, json.encodeToString(ChapterQuoteResponse.serializer(), row))
    }

    private fun decode(body: String): ChapterQuoteResponse? =
        runCatching { json.decodeFromString(ChapterQuoteResponse.serializer(), body) }.getOrNull()
}
