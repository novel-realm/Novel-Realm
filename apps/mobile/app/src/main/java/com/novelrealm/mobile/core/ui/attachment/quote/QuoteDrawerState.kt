package com.novelrealm.mobile.core.ui.attachment.quote

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import com.novelrealm.client.model.NovelQuoteCountResponse
import com.novelrealm.client.model.PageResponseQuoteResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.attachment.drawer.QuoteUse
import com.novelrealm.mobile.core.ui.attachment.drawer.rememberDrawer
import com.novelrealm.mobile.core.ui.card.picture.CardFace
import com.novelrealm.mobile.core.ui.error.toUiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

private const val SEARCH_DELAY_MS = 220L

@Serializable
internal data class QuoteSelection(val query: String = "", val novels: Set<Long> = emptySet())

/** Where the drawer reads the quotes of the member, and their [cards], which a phone may have before the server. */
internal class QuoteReads(
    val page: suspend (QuoteSelection, Int) -> ApiResult<PageResponseQuoteResponse>,
    val counts: suspend () -> ApiResult<List<NovelQuoteCountResponse>>,
    val cards: (List<QuoteResponse>) -> Flow<Map<Long, CardFace>>,
)

@Stable
internal class QuoteDrawerState(
    private val scope: CoroutineScope,
    private val reads: QuoteReads,
    initial: QuoteSelection = QuoteSelection(),
) {
    private var request: Job? = null
    private var counting: Job? = null
    private var following: Job? = null
    private var more = true

    var quotes by mutableStateOf<List<QuoteResponse>>(emptyList())
        private set
    var cards by mutableStateOf<Map<Long, CardFace>>(emptyMap())
        private set
    var selection by mutableStateOf(initial)
        private set
    var nextPage by mutableIntStateOf(0)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<UiText?>(null)
        private set
    var novels by mutableStateOf<List<NovelQuoteCountResponse>?>(null)
        private set
    var countError by mutableStateOf<UiText?>(null)
        private set

    init {
        load()
    }

    fun search(value: String) = replace(selection.copy(query = value), value.isNotBlank())

    fun toggle(id: Long) {
        val ids = selection.novels

        replace(selection.copy(novels = if (id in ids) ids - id else ids + id))
    }

    fun reset() = replace(selection.copy(novels = emptySet()))

    fun filters() {
        if (novels != null || counting?.isActive == true) return

        countError = null
        counting = scope.launch {
            when (val result = reads.counts()) {
                is ApiResult.Success -> novels = result.data
                is ApiResult.Error -> countError = result.toUiText()
            }
        }
    }

    fun next() {
        if (error == null && more && !loading) load()
    }

    fun retry() {
        if (error != null) load()
    }

    private fun replace(filter: QuoteSelection, typing: Boolean = false) {
        if (filter == selection) return

        request?.cancel()
        selection = filter
        nextPage = 0
        following?.cancel()
        quotes = emptyList()
        load(typing)
    }

    private fun load(typing: Boolean = false) {
        loading = true
        error = null

        val filter = selection
        val number = nextPage

        request = scope.launch {
            if (typing) delay(SEARCH_DELAY_MS)

            val answer = reads.page(filter, number)
            ensureActive()

            when (answer) {
                is ApiResult.Success -> {
                    show((quotes + answer.data.content).distinctBy { it.id })
                    nextPage = number + 1
                    more = nextPage < answer.data.totalPages
                }
                is ApiResult.Error -> error = answer.toUiText()
            }

            loading = false
        }
    }

    private fun show(read: List<QuoteResponse>) {
        quotes = read
        following?.cancel()
        following = scope.launch { reads.cards(read).collect { cards = it } }
    }
}

internal fun QuoteUse.accepts(quote: QuoteResponse) = this != QuoteUse.PUBLISH || quote.publishedPostId == null

@Composable
internal fun rememberQuoteDrawerState(reads: QuoteReads): QuoteDrawerState {
    var saved by rememberSerializable { mutableStateOf(QuoteSelection()) }
    val drawer = rememberDrawer { QuoteDrawerState(it, reads, saved) }

    SideEffect(drawer.selection) { saved = drawer.selection }

    return drawer
}
