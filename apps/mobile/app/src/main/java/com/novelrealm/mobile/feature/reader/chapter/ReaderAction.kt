package com.novelrealm.mobile.feature.reader.chapter

import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.preference.reader.ReaderSettingsEditor
import com.novelrealm.mobile.core.data.card.shown.ShownCard

sealed interface ReaderAction {
    data object Back : ReaderAction

    data class CreateCard(val source: CardSource) : ReaderAction

    /** The card of one of the member's quotes, in full. */
    data class OpenCard(val card: ShownCard) : ReaderAction

    data class ShareQuote(val source: CardSource) : ReaderAction

    data class OpenUser(val userId: Long) : ReaderAction

    /** Opens the page of the novel being read, as Mihon's title of the reader. */
    data class OpenNovel(val novelId: Long) : ReaderAction

    data object OpenPrevious : ReaderAction

    /** What only the state of the reader hears of: nothing is loaded nor written for it. */
    sealed interface Heard : ReaderAction

    /** An action of the community asked on a chapter the server has no id for yet, or will not have. */
    data object CommunityPending : Heard

    /** The member asks again for the community of a novel the server did not name. */
    data object RetryCommunity : ReaderAction

    data object OpenNext : ReaderAction

    data object Finish : ReaderAction

    data object Retry : ReaderAction

    /** Opens the page of the chapter on its site, as Mihon's « Open in WebView » of a reader error. */
    data class OpenWebView(val url: String) : ReaderAction

    data object ToggleFavorite : ReaderAction

    /** “Send in a message” for the chapter read. */
    data object SendTo : ReaderAction

    /** The thread the reader was opened for shows: it is not opened again. */
    data object ThreadOpened : ReaderAction

    /** Opens the drawer of the member's quotes, of every novel, over the page. */
    data object OpenQuotes : ReaderAction

    /** Opens the card of [quoteId], a quote of the chapter shown, with its sentence on screen. */
    data class OpenQuote(val quoteId: Long) : Heard

    /** The card asked for shows, or the member read on without it: it is not opened again. */
    data object QuoteOpened : ReaderAction

    /** Opens over the reader the [chapter] another quote was taken from, at its passage. */
    data class OpenChapter(val chapter: CommunityChapter) : ReaderAction

    data class Notify(val message: UiText) : Heard

    data class DismissNotice(val id: Long) : Heard

    /** The page moved to the position [id] pulled from another device: a page built again keeps its own place. */
    data class PulledShown(val id: Long) : Heard

    /** The member moved the page under the banner of a neighbour that failed: they read on. */
    data object DismissFailure : Heard

    /**
     * The page of [chapterId] settled at [position] after the member moved it, [percent] of its text read: 100 once
     * the end of the text shows, which finishes the chapter.
     */
    data class Read(val chapterId: Long, val position: ChapterPosition, val percent: Int) : ReaderAction

    /** The reader left the screen, or came back to it: the time read is counted between the two. */
    data object Paused : ReaderAction

    /** What starts the time read again, or stops it while the reader stays on the screen. */
    sealed interface ReadTime : ReaderAction

    data object Resumed : ReadTime

    /** The member touched the reader, or its page moved: the time read goes on. */
    data object Moved : ReadTime

    /** A panel covers the text, or none does any more: the time read stops meanwhile. */
    data class Covered(val covered: Boolean) : ReadTime

    /** Scrolls the page to a share of its height, from the slider of the bottom bar. */
    data class Seek(val fraction: Float) : ReaderAction

    data object ToggleSettings : ReaderAction

    data object CloseSettings : ReaderAction

    data class UpdatePreferences(val transform: (ReaderSettings) -> ReaderSettings) : ReaderAction

    data object ResetPreferences : ReaderAction

    data class UndoReset(val id: Long) : ReaderAction

    data class Quote(val blockIndex: Int) : ReaderAction
}

internal fun ReaderSettingsEditor.apply(action: ReaderAction) {
    when (action) {
        is ReaderAction.UpdatePreferences -> update(action.transform)
        ReaderAction.ResetPreferences -> reset()
        is ReaderAction.UndoReset -> resolve(action.id, undo = true)
        else -> Unit
    }
}
