package com.novelrealm.mobile.feature.messages.sharing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.core.data.communitypick.AwaitNovelLink
import com.novelrealm.mobile.core.data.communitypick.LinkedBook
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedChapter
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedNovel
import com.novelrealm.mobile.core.ui.link.unlinkedNovelText
import com.novelrealm.mobile.di.appContainer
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
) {
    val kind: MessageKind get() = if (chapter == null) MessageKind.NOVEL else MessageKind.CHAPTER
}

private fun SelectedNovel.linked(book: LinkedBook, chapter: SelectedChapter?) = MessageShareResponse(
    blockIndex = null, chapterId = book.serverChapterId, chapterNumber = chapter?.number?.toInt(), chapterRef = null,
    coverUrl = cover, novelId = book.serverNovelId, novelRef = null, novelTitle = title, quoteId = null,
    quoteText = null, spoiler = false, spoilerHidden = false, novelAuthor = author, chapterTitle = chapter?.name,
    chapterUnnumbered = chapter != null && chapter.number == null,
    chapterSourceNumber = chapter?.number?.toBigDecimal())

internal sealed interface ShareBookAction {
    data class Link(val novel: SelectedNovel, val chapter: SelectedChapter?) : ShareBookAction
    data object Retry : ShareBookAction
    data object Close : ShareBookAction
}

internal class ShareBookViewModel(private val links: AwaitNovelLink) : ViewModel() {
    private val state = MutableStateFlow(ShareBookUiState())
    val uiState: StateFlow<ShareBookUiState> = state
    private var pending: Job? = null

    fun onAction(action: ShareBookAction) {
        when (action) {
            is ShareBookAction.Link -> link(action.novel, action.chapter)
            ShareBookAction.Retry -> state.value.novel?.let { link(it, state.value.chapter) }
            ShareBookAction.Close -> {
                pending?.cancel()
                state.value = ShareBookUiState()
            }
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
        val Factory = viewModelFactory { initializer { ShareBookViewModel(appContainer().communityBooks.links) } }
    }
}
