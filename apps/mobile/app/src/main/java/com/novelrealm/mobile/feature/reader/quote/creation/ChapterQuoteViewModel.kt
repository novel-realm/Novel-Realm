package com.novelrealm.mobile.feature.reader.quote.creation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.quotecreation.QuoteCreation
import com.novelrealm.mobile.core.data.quotecreation.QuoteOwner
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isGone
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.noticequeue.DeferredCommits
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuotes
import com.novelrealm.mobile.feature.reader.quote.placement.placeQuote
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.feature.reader.quote.selection.aroundWords
import com.novelrealm.mobile.feature.reader.quote.selection.toRequest
import java.util.UUID
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class Draft(val quote: KeptQuote, val request: CreateQuoteRequest) {
    var cancelled = false
    var saved: KeptQuote? = null
    var failure: ApiResult.Error? = null
}

class ChapterQuoteViewModel(
    private val chapterId: Long,
    private val quoteRepository: QuoteRepository,
    private val anchorRepository: AnchorRepository,
    private val owner: QuoteOwner = QuoteOwner(),
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(ChapterQuoteUiState())
    val uiState: StateFlow<ChapterQuoteUiState> = mutableUiState.asStateFlow()
    private val keptQuotes: KeptQuotes get() = uiState.value.keptQuotes

    private val drafts = mutableMapOf<Long, Draft>()
    private var temporaryId = 0L
    private val removals = DeferredCommits<KeptQuote>(viewModelScope) { pending ->
        mutableUiState.update { it.copy(removals = pending) }
    }

    internal suspend fun followQuotes() {
        val anchors = anchorRepository.cached(chapterId) ?: return

        quoteRepository.inChapter(chapterId) { rows ->
            anchorRepository.placeInChapter(anchors, rows, ChapterAnchors::placeQuote)
        }.collect { placed -> changeQuotes { withPlaced(placed) } }
    }

    fun onAction(action: ChapterQuoteAction) {
        when (action) {
            is ChapterQuoteAction.OnPage -> mutableUiState.update { it.after(action) }
            ChapterQuoteAction.Save -> save()
            is ChapterQuoteAction.Remove -> remove(action)
            is ChapterQuoteAction.NoticeEnded -> {
                if (!removals.resolve(action.id, action.undo)) {
                    mutableUiState.update { it.copy(failure = it.failure?.takeUnless { n -> n.id == action.id }) }
                }
            }
            ChapterQuoteAction.Leave -> {
                uiState.value.removals.forEach { removals.resolve(it.notice.id, undo = false) }
                mutableUiState.update {
                    it.copy(
                        selection = null,
                        error = null,
                        failure = null,
                        keptQuotes = it.keptQuotes.onCard { pageLeft() },
                    )
                }
            }
        }
    }

    private fun save() {
        val selection = uiState.value.selection ?: return
        val range = anchorRepository.cached(chapterId)?.let { selection.aroundWords(it.blocks) } ?: selection
        val removed = uiState.value.removals.find { !it.sent && it.key.range == range }
        removed?.let { removals.resolve(it.notice.id, undo = true) }

        val known = keptQuotes.quotes.find { it.range == range }
            ?: removed?.key?.let(keptQuotes::restorable)?.takeIf { it.id > 0 && it.range == range }

        if (known == null) create(range) else mutableUiState.update { it.withCard(known, fresh = false) }
    }

    private fun create(range: QuoteRange) {
        val request = range.toRequest(anchorRepository.cached(chapterId))
        val text = request.text

        if (text == null) {
            mutableUiState.update { it.copy(error = UiText.Resource(R.string.reader_community_off_message)) }

            return
        }

        val quote = KeptQuote(--temporaryId, text, range)
        val draft = Draft(quote, request)
        drafts[quote.id] = draft
        mutableUiState.update { it.copy(keptQuotes = it.keptQuotes.withQuote(quote)).withCard(quote, fresh = true) }

        write {
            if (draft.cancelled) {
                drafts.remove(quote.id)

                return@write
            }

            when (val result = quoteRepository.keep(chapterId, request) { draft.cancelled }) {
                is ApiResult.Success -> confirm(draft, result.data)
                is ApiResult.Error -> {
                    draft.failure = result

                    val shown = keptQuotes.card?.quote == quote
                    val kept = keptQuotes.byId(quote.id) != null

                    changeQuotes { without(quote.id) }

                    // Once the reader has left, nobody hears of it: the save goes again before their next reading.
                    if (viewModelScope.isActive) quoteRepository.submissions.failed(chapterId, request)

                    if (kept) report(result, quote.range.takeIf { shown })
                }
            }

            drafts.remove(quote.id)
        }
    }

    private fun confirm(draft: Draft, result: QuoteCreation) {
        val saved = KeptQuote.of(result.quote, draft.quote.range)
        draft.saved = saved

        when {
            draft.cancelled && !result.created -> changeQuotes { withQuote(saved) }
            draft.quote in keptQuotes.quotes -> changeQuotes { withConfirmed(draft.quote, saved, result.created) }
            // Taken back before this answer, the quote is already deleted, unless its deletion waits for the network.
            !draft.cancelled || quoteRepository.submissions.isCancelled(chapterId, draft.request) ->
                changeQuotes { without(saved.id) }
        }
    }

    private fun remove(action: ChapterQuoteAction.Remove) {
        val card = keptQuotes.card?.takeIf { it.quote.id == action.id && it.fresh == action.fresh } ?: return
        val quote = card.quote
        val draft = drafts[quote.id]

        changeQuotes { without(quote.id) }

        if (action.fresh) {
            if (draft == null) write { delete(quote) } else {
                draft.cancelled = true
                quoteRepository.submissions.cancel(chapterId, draft.request)
            }

            return
        }

        val message = UiText.Resource(R.string.profile_quote_removed_message)

        removals.stage(quote, message, restore = { restore(quote, draft) }) {
            quoteRepository.submissions.chapterWrites.withLock(chapterId) {
                val saved = draft?.saved ?: quote

                if (saved.id > 0) delete(saved)
                else if (draft != null) quoteRepository.submissions.cancel(chapterId, draft.request)
            }
        }
    }

    private fun restore(quote: KeptQuote, draft: Draft?) {
        val error = draft?.failure ?: return changeQuotes { withRestored(draft?.saved ?: quote) }
        val selection = uiState.value.selection

        if (selection != quote.range) {
            report(error, quote.range.takeIf { selection == null && keptQuotes.card == null })
        }
    }

    private suspend fun delete(quote: KeptQuote) {
        if (!owner.current()) return

        val result = quoteRepository.delete(quote.id)

        if (result is ApiResult.Error && !result.isGone) {
            changeQuotes { withRestored(quote) }
            report(result)
        } else {
            changeQuotes { copy(hidden = hidden - quote.id) }
        }
    }

    private fun report(error: ApiResult.Error, retry: QuoteRange? = null) {
        if (retry != null) {
            mutableUiState.update { it.copy(selection = retry, error = error.toUiText()) }

            return
        }

        val notice = NrNotice(UUID.randomUUID().toString(), error.toUiText())

        mutableUiState.update { it.copy(failure = notice) }
    }

    private fun changeQuotes(change: KeptQuotes.() -> KeptQuotes) =
        mutableUiState.update { it.copy(keptQuotes = it.keptQuotes.change()) }

    // Another reader of this chapter can open before cancellation gets the id it must delete.
    private fun write(operation: suspend () -> Unit) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                quoteRepository.submissions.chapterWrites.withLock(chapterId) { if (owner.current()) operation() }
            }
        }
    }

    companion object {
        fun factory(chapterId: Long): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                ChapterQuoteViewModel(chapterId, container.quoteRepository, container.anchorRepository,
                    QuoteOwner(container.sessionStore.account))
            }
        }
    }
}
