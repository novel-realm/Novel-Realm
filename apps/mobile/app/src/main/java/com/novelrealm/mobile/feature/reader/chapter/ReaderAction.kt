package com.novelrealm.mobile.feature.reader.chapter

import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.preference.reader.ReaderPreferences
import com.novelrealm.mobile.core.preference.reader.ReaderSettings

sealed interface ReaderAction {
    data object Back : ReaderAction

    data class CreateCard(val source: CardSource) : ReaderAction

    data class OpenUser(val userId: Long) : ReaderAction

    /** Opens the page of the novel being read, as Mihon's title of the reader. */
    data class OpenNovel(val novelId: Long) : ReaderAction

    data object OpenPrevious : ReaderAction

    /** An action of the community asked on a chapter the server has no id for yet, or will not have. */
    data object CommunityPending : ReaderAction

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

    data class DismissNotice(val id: Long) : ReaderAction

    /** The page moved to the position [id] pulled from another device: a page built again keeps its own place. */
    data class PulledShown(val id: Long) : ReaderAction

    /** The member moved the page under the banner of a neighbour that failed: they read on. */
    data object DismissFailure : ReaderAction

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

    data class Quote(val blockIndex: Int) : ReaderAction
}

/** Applies an action on the reader's settings, and ignores any other. */
internal fun ReaderPreferences.apply(action: ReaderAction) {
    if (action is ReaderAction.UpdatePreferences) update(action.transform)
    else if (action == ReaderAction.ResetPreferences) set(ReaderSettings.DEFAULT)
}
