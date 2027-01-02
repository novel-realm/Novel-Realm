package com.novelrealm.mobile.feature.reader.chapter

import androidx.lifecycle.SavedStateHandle
import androidx.navigation3.runtime.NavKey
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.data.chapteractivity.PassageLanding
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.isTransient
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentPanel
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.core.ui.opening.Opening
import com.novelrealm.mobile.core.ui.opening.TracedRoute
import com.novelrealm.mobile.feature.reader.passage.social.MovedPassage
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.feature.reader.passage.text.NO_BLOCK
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

private const val ANCHOR_ATTEMPTS = 3
private const val ANCHOR_RETRY_MILLIS = 1_000L

/** No comment to reach: the reader opens as it would from the novel. */
const val NO_COMMENT = -1L

/**
 * The reader on the chapter [chapterId] of the phone's database. [block] is the passage to reach and highlight, as a
 * quote or a passage comment asks; [commentId] the comment to show; [anchor] where the passage of [block] was written
 * (`StoredAnchor.encode`), which the reader places on its text rather than trusting [block]; [quoteId] the member's
 * own quote whose card opens there.
 */
@Serializable
data class ReaderRoute(
    val chapterId: Long,
    val block: Int? = null,
    val commentId: Long? = null,
    val anchor: String? = null,
    val quoteId: Long? = null,
) : NavKey, TracedRoute {
    override val opening: Opening get() = Opening.Reader

    companion object {
        /** The chapter [chapterId] with the discussion under it open, at the comment [commentId] when there is one. */
        fun discussion(chapterId: Long, commentId: Long? = null) =
            ReaderRoute(chapterId, commentId = commentId ?: NO_COMMENT)
    }
}

/**
 * Where the passage of the route was written. A tap on its comment asks to see it, a spoiler included. Null when the
 * server does not say, or still does not answer after a few attempts: the index of the route serves then.
 */
internal suspend fun ReaderRoute.passageTarget(anchors: AnchorRepository): StoredAnchor? = when {
    anchor != null -> StoredAnchor.decode(anchor)
    commentId != null -> anchors.writtenAnchor(commentId)
    else -> null
}

/** The anchor of a comment is asked again when it fails for now: its thread opens once, so not on a lost answer. */
private suspend fun AnchorRepository.writtenAnchor(commentId: Long): StoredAnchor? {
    var answer = annotation(commentId, reveal = true)
    var attempts = 1

    while (answer is ApiResult.Error && answer.isTransient && attempts < ANCHOR_ATTEMPTS) {
        delay(ANCHOR_RETRY_MILLIS)
        answer = annotation(commentId, reveal = true)
        attempts++
    }

    return answer.dataOrNull()?.let(StoredAnchor::of)
}

/** The thread of the comment the route names on its passage, which landed at [landing], or stands at its index. */
internal fun ReaderRoute.threadAt(landing: PassageLanding?): PassageSocialAction.OpenThread? {
    val index = block

    return if (index == null || commentId == null) null else when (landing) {
        is PassageLanding.Found -> PassageSocialAction.OpenThread(landing.block, commentId, landed = landing.anchor)
        is PassageLanding.Moved -> PassageSocialAction.OpenThread(NO_BLOCK, commentId,
            MovedPassage(listOf(landing.anchor), landing.anchor.excerpt))
        null -> PassageSocialAction.OpenThread(index, commentId)
    }
}

data class ReaderNavigation(
    val onBack: () -> Unit,
    val palette: ReactionPalette,
    val onOpenUser: (Long) -> Unit = {},
    val onCreateCard: (CardSource) -> Unit = {},
    val onOpenCard: (ShownCard) -> Unit = {},
    /** “Send in a message” for the chapter read: the root opens its sheet over the reader. */
    val onSendTo: (MessageShareResponse) -> Unit = {},
    /** Opens the sharing sheet with the saved quote and its current design. */
    val onShareQuote: (CardSource) -> Unit,
    /** The drawer of the member's quotes. */
    val attachments: AttachmentPanel,
    /** The chapter one of these quotes was taken from, when the reader shows another. */
    val onOpenChapter: (CommunityChapter) -> Unit,
    /** The page of the novel being read, by its id on the phone. */
    val onOpenNovel: (Long) -> Unit = {},
    /** The page of the chapter on its site, in the WebView, as the source of its novel opens it. */
    val onOpenWebView: (url: String, sourceId: Long?) -> Unit = { _, _ -> },
)

// The reader moves between chapters without changing its route, and the navigation restores only the route after the
// death of the process: the reader keeps the chapter it shows under a key of its own, apart from the route's names.
private const val READING_CHAPTER_KEY = "readingChapterId"

private const val PASSAGE_OPENED_KEY = "passageOpened"

/** Whether the thread or the card the route asks for opened: once is enough, even after the death of the process. */
internal var SavedStateHandle.passageOpened: Boolean
    get() = get<Boolean>(PASSAGE_OPENED_KEY) == true
    set(opened) = set(PASSAGE_OPENED_KEY, opened)

/** The chapter the reader showed last, or the route's before it showed any. */
internal fun SavedStateHandle.readingChapter(): Long =
    get<Long>(READING_CHAPTER_KEY) ?: toRoute<ReaderRoute>().chapterId

/** Keeps [chapterId] as the chapter being read. */
internal fun SavedStateHandle.showReading(chapterId: Long) {
    set(READING_CHAPTER_KEY, chapterId)
}
