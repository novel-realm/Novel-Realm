package com.novelrealm.mobile.feature.reader.chapter

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.chapteractivity.PassageLanding
import com.novelrealm.mobile.core.data.chaptertext.ChapterText
import com.novelrealm.mobile.core.data.chaptertext.SOURCE_MISSING
import com.novelrealm.mobile.core.data.chaptertext.withText
import com.novelrealm.mobile.core.data.link.LinkStanding
import com.novelrealm.mobile.core.designsystem.connectivity.networkAvailable
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrMessageActionSpec
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isConnectionFailure
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.novel.chapterDisplayTitle
import com.novelrealm.mobile.feature.reader.failure.ReaderSiteFailure
import com.novelrealm.mobile.feature.reader.failure.readerSiteFailure
import com.novelrealm.mobile.feature.reader.failure.siteFailureMessage
import com.novelrealm.mobile.feature.reader.page.Community
import com.novelrealm.mobile.feature.reader.page.NO_CHAPTER_ID
import com.novelrealm.mobile.feature.reader.page.PageDisplay
import com.novelrealm.mobile.feature.reader.page.PageOpening
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.feature.reader.passage.text.NO_BLOCK
import com.novelrealm.mobile.feature.reader.session.ChapterCommunity
import com.novelrealm.mobile.feature.reader.session.ReaderChapter
import com.novelrealm.mobile.feature.reader.session.ViewerChapters
import com.novelrealm.mobile.feature.reader.style.ReaderStyle

data class ReaderNotice(val id: Long, val message: UiText)

/** The novel of the chapter read, as the bars and the cards name it. */
data class ReaderNovel(val id: Long, val title: String, val author: String?, val cover: String?)

/** A position another device wrote for the chapter on the page, which the page moves to; [id] tells two apart. */
data class PulledPosition(val id: Long, val position: ChapterPosition)

/**
 * Why the text did not come: the site's failure, worded, or another, with its words; [offline] when no answer came,
 * which the reader words as the device offline when it is.
 */
data class ReaderFailure(val message: UiText, val site: ReaderSiteFailure? = null, val offline: Boolean = false)

internal fun ApiResult.Error.toReaderFailure(): ReaderFailure =
    if (reason == SOURCE_MISSING)
        ReaderFailure(UiText.Resource(R.string.source_not_installed_message, listOf(message)))
    else ReaderFailure(toUiText(), readerSiteFailure(), isConnectionFailure)

data class ReaderUiState(
    /** What the reader was opened for, whose passage applies to the chapter it names only. */
    val route: ReaderRoute = ReaderRoute(chapterId = 0L),
    val isLoading: Boolean = true,
    /** A neighbour is loading in place of the current chapter, which stays on screen with its bars meanwhile. */
    val loadingAdjacent: Boolean = false,
    val failure: ReaderFailure? = null,
    val chapter: ChapterText? = null,
    val language: String = "",
    val novel: ReaderNovel? = null,
    val pageUrl: String? = null,
    /** The source of the novel read, once its chapter is, even when its text did not come. */
    val sourceId: Long? = null,
    /** The chapter read among its novel's chapters, once their list is read. */
    val viewer: ViewerChapters? = null,
    /** Where the page opens [chapter]: the position kept for it, the start for a chapter read. */
    val opening: ChapterPosition = ChapterPosition.START,
    val pulled: PulledPosition? = null,
    val isBookmarked: Boolean = false,
    val isRead: Boolean = false,
    val notices: List<ReaderNotice> = emptyList(),
    val preferences: ReaderSettings = ReaderSettings.DEFAULT,
    val community: ChapterCommunity = ChapterCommunity(Community.CONNECTING),
    /** The hashes of the paragraphs of [chapter], which what the member quotes is anchored by, once linked. */
    val anchors: ChapterAnchors? = null,
    /** Where the passage the route opens [chapter] on landed, once placed by its anchor. */
    val passage: PassageLanding? = null,
    /** The thread the route asks for, to open once: its passage is located, and its community ready, by then. */
    val thread: PassageSocialAction.OpenThread? = null,
    /** The member's quote whose card opens once the chapter holds it: the route's, or one picked in their drawer. */
    val askedQuoteId: Long? = null,
) {
    val previousChapter: Chapter? get() = viewer?.prevChapter

    val nextChapter: Chapter? get() = viewer?.nextChapter

    val hasPrevious: Boolean get() = previousChapter != null

    val hasNext: Boolean get() = nextChapter != null

    /** The server's id the comments, reactions and quotes of the chapter go by; none while its community waits. */
    val socialChapterId: Long
        get() = community.link.serverChapterId?.takeIf { community.community == Community.READY } ?: NO_CHAPTER_ID

    /** The paragraph the page brings into view: where the passage of the route landed, else the index it names. */
    val requestedBlock: Int
        get() = when {
            chapter?.id != route.chapterId -> NO_BLOCK
            passage == null -> route.block ?: NO_BLOCK
            else -> (passage as? PassageLanding.Found)?.block ?: NO_BLOCK
        }

    /** The comment to show in the discussion under the chapter, for a route that names no passage. */
    val discussionComment: Long
        get() = route.commentId?.takeIf { chapter?.id == route.chapterId && route.block == null } ?: NO_COMMENT

    /** Whether the member opened the chapter to read it, rather than for a passage or a comment. */
    internal val openedToRead: Boolean
        get() = chapter?.id != route.chapterId || route.commentId == null && route.block == null

    /** How the page shows the community: its marks in the text wait for it to be ready. */
    fun display(style: ReaderStyle): PageDisplay {
        val ready = community.community == Community.READY

        return PageDisplay(style, preferences.inTextComments && ready, preferences.inTextReactions && ready,
            community.community, preferences.inTextQuotes && ready)
    }

    /**
     * [opened] shown with its text [content], the page at [opening]: its neighbours kept when [viewer] is the list of
     * that chapter, its community connecting again.
     */
    internal fun shown(
        opened: ReaderChapter,
        content: String,
        opening: ChapterPosition,
        viewer: ViewerChapters?,
    ): ReaderUiState {
        val chapter = opened.chapter
        val novel = opened.novel

        return copy(isLoading = false, loadingAdjacent = false, failure = null, chapter = chapter.withText(content),
            novel = ReaderNovel(novel.id, novel.title, novel.author, novel.thumbnailUrl), pageUrl = opened.pageUrl,
            sourceId = novel.source, language = opened.language,
            viewer = viewer?.takeIf { it.currChapter.id == chapter.id },
            opening = opening, pulled = null,
            isBookmarked = chapter.bookmark, isRead = chapter.read, community = ChapterCommunity(Community.CONNECTING),
            anchors = null, passage = null, thread = null,
            askedQuoteId = askedQuoteId.takeIf { chapter.id == route.chapterId })
    }

    /** The neighbour [action] opens, previous or next. */
    internal fun neighbour(action: ReaderAction): Chapter? =
        if (action == ReaderAction.OpenPrevious) previousChapter else nextChapter

    /** A text asked for: in place of the chapter shown, which stays meanwhile, or on the skeleton without one. */
    internal fun loading(): ReaderUiState =
        copy(isLoading = chapter == null, loadingAdjacent = chapter != null, failure = null)

    /** The text of a novel of [source] that did not come, for [failure]: the loading over, the chapter shown kept. */
    internal fun failed(failure: ReaderFailure, source: Long? = sourceId): ReaderUiState =
        copy(isLoading = false, loadingAdjacent = false, failure = failure, sourceId = source)

    /**
     * The passage of the route placed at [landing], its [thread] to open. A comment whose passage is gone opens its
     * thread apart; a quote opens nothing, and a notice added under [noticeId] says that its passage is gone.
     */
    internal fun located(landing: PassageLanding?, thread: PassageSocialAction.OpenThread?, noticeId: Long) =
        copy(passage = landing, thread = thread).let {
            if (landing is PassageLanding.Moved && route.commentId == null) it.copy(askedQuoteId = null)
                .withNotice(noticeId, UiText.Resource(R.string.reader_quote_moved_notice)) else it
        }

    internal fun withNotice(id: Long, message: UiText): ReaderUiState =
        copy(notices = notices + ReaderNotice(id, message))
}

/** The state [action] leaves, a notice it adds taking the id [noticeId]. */
internal fun ReaderUiState.heard(action: ReaderAction.Heard, noticeId: Long): ReaderUiState = when (action) {
    is ReaderAction.PulledShown -> if (pulled?.id == action.id) copy(pulled = null) else this
    is ReaderAction.OpenQuote -> copy(askedQuoteId = action.quoteId)
    is ReaderAction.Notify -> withNotice(noticeId, action.message)
    is ReaderAction.DismissNotice -> copy(notices = notices.filterNot { it.id == action.id })
    ReaderAction.CommunityPending -> withNotice(noticeId, communityNotice(community.community))
    ReaderAction.DismissFailure -> copy(failure = null)
}

/** Where the page shows the chapter first: where it was left, at the passage or the discussion asked, or saved. */
internal fun ReaderUiState.opening(screen: ReaderScreenState): PageOpening = when {
    screen.visit.initialized -> screen.visit.kept
    chapter?.id == route.chapterId && route.commentId != null && route.block == null -> PageOpening.Discussion
    screen.focus.requestedBlock >= 0 -> PageOpening.Passage(screen.focus.requestedBlock)
    opening != ChapterPosition.START -> PageOpening.Saved(opening)
    else -> PageOpening.Top
}

internal val ChapterText.displayTitle: UiText get() = chapterDisplayTitle(title, chapterNumber)

internal val Chapter.displayTitle: UiText get() = chapterDisplayTitle(name, chapterNumber)

/** A hyphen between two letters, after which a heading may break. */
private val HYPHEN_IN_WORD = Regex("""(?<=\p{L})-(?=\p{L})""")

/**
 * The heading [title] with a break allowed after each hyphen of a compound word, which Android's line breaker does not
 * offer by itself: « Two-Hundred-and-Seventy-Seven » wraps at a hyphen rather than inside « Seven ».
 */
internal fun breakableHeading(title: String): String = title.replace(HYPHEN_IN_WORD, "-​")

/** What the reader says when the community of the chapter is asked for before it is ready. */
internal fun communityNotice(community: Community): UiText = when (community) {
    Community.OFF -> UiText.Resource(R.string.reader_community_off_notice)
    Community.DELAYED -> LinkStanding.DELAYED.notice
    Community.CHAPTER_DELAYED -> UiText.Resource(R.string.reader_community_off_message)
    Community.REFUSED -> LinkStanding.REFUSED.notice
    Community.PERSONAL -> LinkStanding.PERSONAL.notice
    Community.READY, Community.CONNECTING -> UiText.Resource(R.string.reader_community_connecting_notice)
}

/**
 * What the reader shows: a text on the page keeps it and its bars whatever becomes of a neighbour, whose [failure] is
 * told over it instead.
 */
@Composable
internal fun readerPhase(uiState: ReaderUiState, failure: NrMessage?): NrPhase = when {
    uiState.isLoading -> NrPhase.Loading(NrSkeletonPattern.Text)
    !uiState.chapter?.content.isNullOrBlank() -> NrPhase.Content
    failure != null -> NrPhase.Error(failure)
    else -> NrPhase.Empty(NrMessage(stringResource(R.string.reader_phase_empty_title), ""))
}

/** Why the text asked for did not come, and what the member can do about it. */
@Composable
internal fun failureMessage(failure: ReaderFailure, onAction: (ReaderAction) -> Unit): NrMessage {
    val retry = NrMessageActionSpec(stringResource(R.string.common_retry), { onAction(ReaderAction.Retry) })

    return when {
        failure.site != null -> siteFailureMessage(failure.site, retry) { onAction(ReaderAction.OpenWebView(it)) }
        failure.offline && !networkAvailable() -> NrMessage(stringResource(R.string.reader_phase_offline_title),
            stringResource(R.string.reader_phase_offline_message), retry)
        else -> NrMessage(stringResource(R.string.reader_phase_unavailable_title), failure.message.resolve(), retry)
    }
}
