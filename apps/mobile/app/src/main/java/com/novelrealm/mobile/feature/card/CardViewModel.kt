package com.novelrealm.mobile.feature.card

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.card.prints.export.CardExport
import com.novelrealm.mobile.core.data.card.prints.styles.CardStyles
import com.novelrealm.mobile.core.data.card.shown.CardAnchors
import com.novelrealm.mobile.core.data.card.shown.CardOrigin
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.data.card.shown.face
import com.novelrealm.mobile.core.data.communitybook.CommunityBook
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.data.communitybook.quotedChapter
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isConnectionFailure
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Shows the cards of its route, the member's own as they are now, and does one thing at a time with the one shown. */
internal class CardViewModel(handle: SavedStateHandle, private val anchors: CardAnchors,
    private val styles: CardStyles, private val export: CardExport) : ViewModel() {
    private val route = handle.toRoute<CardRoute>()
    private val state = MutableStateFlow(CardUiState(route.shown(), route.index))
    val uiState: StateFlow<CardUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            styles.styles.map { kept -> kept.map { it.look.unnamed }.toSet() }
                .collect { looks -> state.update { it.copy(styles = looks) } }
        }

        for (card in state.value.cards.filter(ShownCard::shareable)) {
            if (card.origin is CardOrigin.Quote) follow(card.origin, card.source)
            else card.source.quoteId?.let(::checkQuote)
        }
    }

    fun onAction(action: CardAction) {
        when (action) {
            is CardAction.Show -> state.update { it.copy(index = action.index) }
            CardAction.OpenNovel -> run(CardTask.OPEN, ::openNovel)
            CardAction.KeepStyle -> run(CardTask.KEEP, ::keepStyle)
            is CardAction.Download -> run(CardTask.DOWNLOAD) { download(it, action.document) }
            CardAction.NovelOpened -> state.update { it.copy(novel = null) }
            CardAction.NoticeShown -> state.update { it.copy(notice = null) }
        }
    }

    private fun follow(origin: CardOrigin.Quote, source: CardSource) {
        viewModelScope.launch {
            anchors.follow(origin, source).collect { latest ->
                state.update { shown ->
                    shown.copy(cards = shown.cards.map { if (it.origin == origin) it.copy(source = latest) else it })
                }
            }
        }
    }

    /** The member's card of a post or a message is only looked at once its quote is deleted. */
    private fun checkQuote(id: Long) {
        viewModelScope.launch {
            if (!anchors.isGone(id)) return@launch

            state.update { shown -> shown.copy(cards = shown.cards.map { it.withoutQuote(id) }) }
        }
    }

    private fun run(task: CardTask, work: suspend (ShownCard) -> UiText?) {
        val card = state.value.current?.takeIf { state.value.task == null } ?: return

        state.update { it.copy(task = task) }

        viewModelScope.launch {
            val failure = work(card)

            state.update {
                it.copy(task = null, notice = failure?.let { words -> CardNotice(it.notices, words) },
                    notices = it.notices + 1, done = it.done + if (failure == null && task.keeps) 1 else 0)
            }
        }
    }

    private suspend fun openNovel(card: ShownCard): UiText? {
        val novel = when (val anchor = anchors.of(card.origin)) {
            is ApiResult.Success -> anchor.data.quotedChapter((card.origin as? CardOrigin.Quote)?.id)
            is ApiResult.Error -> card.source.passage.book()?.takeIf { anchor.isConnectionFailure }
                ?: return anchor.toUiText()
        }

        state.update { it.copy(novel = novel) }

        return null
    }

    private suspend fun keepStyle(card: ShownCard): UiText? {
        val recipe = card.source.print?.recipe?.takeIf { it.look.unnamed !in state.value.styles } ?: return null
        val kept = styles.keep(recipe)

        if (kept is ApiResult.Success) state.update { it.copy(styles = it.styles + recipe.look.unnamed) }

        return (kept as? ApiResult.Error)?.toUiText()
    }

    private suspend fun download(card: ShownCard, document: Uri?): UiText? {
        val failure = export.download(card.source, document)

        if (failure == null) state.update { it.copy(downloaded = it.downloaded + card.source.face) }

        return failure
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                with(appContainer()) {
                    val anchors = CardAnchors(quoteRepository, socialPublicationRepository,
                        messageRepository, cardStore)

                    CardViewModel(createSavedStateHandle(), anchors, cardStyles, cardExport)
                }
            }
        }
    }
}

private fun ShownCard.withoutQuote(id: Long) =
    if (source.quoteId == id) copy(source = source.copy(quoteId = null)) else this

/** The chapter of the passage as the card names it, for a phone without a network. */
private fun CardPassage.book(): CommunityBook? {
    val novel = CommunityNovel(novelId, novelRef)

    return chapterRef?.let { CommunityChapter(novel, it.chapterId, it) }
}
