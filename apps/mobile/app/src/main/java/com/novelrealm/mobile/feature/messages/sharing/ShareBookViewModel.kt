package com.novelrealm.mobile.feature.messages.sharing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.store.cards.CardStore
import com.novelrealm.mobile.core.data.card.store.cards.card
import com.novelrealm.mobile.core.data.communitypick.AwaitNovelLink
import com.novelrealm.mobile.core.data.communitypick.LinkedBook
import com.novelrealm.mobile.core.data.messageoutbox.DraftBook
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedChapter
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedNovel
import com.novelrealm.mobile.core.ui.link.unlinkedNovelText
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

internal data class ShareBookUiState(
    val novel: SelectedNovel? = null,
    val chapter: SelectedChapter? = null,
    val linking: Boolean = false,
    val error: UiText? = null,
    val card: MessageShareResponse? = null,
    /** The card of a quote as it is sent; null while a book is chosen, and for the words alone. */
    val print: CardPrint? = null,
) {
    /** What the member chose, once the server's own names of it are known. */
    val chosen: ConversationAction.Share? get() {
        val share = card ?: return null
        val book = novel?.let { DraftBook(it.novelId, chapter?.chapterId, chapter?.number) }
        val kind = when {
            share.quoteId != null -> MessageKind.QUOTE
            chapter == null -> MessageKind.NOVEL
            else -> MessageKind.CHAPTER
        }

        return ConversationAction.Share(kind, share, book, print)
    }
}

private fun SelectedNovel.linked(book: LinkedBook, chapter: SelectedChapter?) = MessageShareResponse(
    blockIndex = null, chapterId = book.serverChapterId, chapterNumber = chapter?.number?.toInt(), chapterRef = null,
    coverUrl = cover, novelId = book.serverNovelId, novelRef = null, novelTitle = title, quoteId = null,
    quoteText = null, spoiler = false, spoilerHidden = false, novelAuthor = author, chapterTitle = chapter?.name,
    chapterUnnumbered = chapter != null && chapter.number == null,
    chapterSourceNumber = chapter?.number?.toBigDecimal())

internal sealed interface ShareBookAction {
    data class Link(val novel: SelectedNovel, val chapter: SelectedChapter?) : ShareBookAction
    data class Quote(val quote: QuoteResponse) : ShareBookAction
    data object Retry : ShareBookAction
    data object Close : ShareBookAction
}

internal class ShareBookViewModel(private val links: AwaitNovelLink, private val cards: CardStore) : ViewModel() {
    private val state = MutableStateFlow(ShareBookUiState())
    val uiState: StateFlow<ShareBookUiState> = state
    private var pending: Job? = null

    fun onAction(action: ShareBookAction) {
        when (action) {
            is ShareBookAction.Link -> link(action.novel, action.chapter)
            is ShareBookAction.Quote -> share(action.quote)
            ShareBookAction.Retry -> state.value.novel?.let { link(it, state.value.chapter) }
            ShareBookAction.Close -> {
                pending?.cancel()
                state.value = ShareBookUiState()
            }
        }
    }

    private fun share(quote: QuoteResponse) {
        pending = viewModelScope.launch {
            val source = cards.card(quote)
            val card = source.passage.messageShare(quote.id).copy(chapterId = quote.chapterId, spoiler = quote.spoiler)

            state.value = ShareBookUiState(card = card, print = source.print)
        }
    }

    private fun link(novel: SelectedNovel, chapter: SelectedChapter?) {
        if (state.value.linking || state.value.card != null) return

        val selection = ShareBookUiState(novel, chapter)
        state.value = selection.copy(linking = true)
        pending = viewModelScope.launch {
            val answer = links.await(novel.novelId, chapter?.chapterId)
            ensureActive()

            val card = answer.book?.let { novel.linked(it, chapter) }
            val error = if (card == null) unlinkedNovelText(answer.standing.refused) else null

            state.value = selection.copy(card = card, error = error)
        }
    }

    companion object {
        val Factory = viewModelFactory { initializer {
            with(appContainer()) { ShareBookViewModel(communityBooks.links, cardStore) }
        } }
    }
}
