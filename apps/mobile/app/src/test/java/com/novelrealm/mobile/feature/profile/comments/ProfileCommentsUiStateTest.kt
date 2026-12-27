package com.novelrealm.mobile.feature.profile.comments

import com.novelrealm.client.model.MemberCommentKind
import com.novelrealm.client.model.MemberCommentResponse
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.discussion.COMMENT_REMOVED
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.feature.profile.paging.ProfilePage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

private const val FIRST_CHAPTER = 10L
private const val SECOND_CHAPTER = 11L

class ProfileCommentsUiStateTest {
    @Test
    fun aRunOfCommentsInOneChapterNamesTheChapterOnce() {
        val comments = listOf(comment(1, FIRST_CHAPTER), comment(2, FIRST_CHAPTER), comment(3, SECOND_CHAPTER),
            comment(4, FIRST_CHAPTER))

        val rows = commentRows(comments)

        assertEquals(listOf(true, false, true, true), rows.map { it.context })
    }

    @Test
    fun aCommentUnderAChapterAndOneOnAPassageWithTheSameNumberStayApart() {
        val chapter = comment(7, FIRST_CHAPTER)
        val passage = comment(7, FIRST_CHAPTER, MemberCommentKind.PASSAGE)

        assertNotEquals(chapter.rowId, passage.rowId)
        assertNotEquals(chapter.rowKey, passage.rowKey)
    }

    @Test
    fun aCommentBeingDeletedLeavesTheListAndTheNextOneNamesItsChapter() {
        val first = comment(1, FIRST_CHAPTER)
        val second = comment(2, FIRST_CHAPTER)
        val state = ProfileCommentsUiState(page = ProfilePage(listOf(first, second), loading = false),
            removals = listOf(PendingCommit(first, NrNotice("removal",
                COMMENT_REMOVED, UiText.Resource(R.string.common_undo)))))

        assertEquals(listOf(CommentRow(second, true, first = true)), state.rows)
    }

    @Test
    fun aRevealThatFailedSaysSoOnItsOwnComment() {
        val comments = listOf(comment(1, FIRST_CHAPTER), comment(2, FIRST_CHAPTER))
        val offline = ApiResult.Error(null, "offline")
        val state = ProfileCommentsUiState(page = ProfilePage(comments, loading = false,
            revealErrors = mapOf(comments.last().rowId to offline)))

        assertEquals(listOf(null, offline), state.rows.map { it.revealError })
    }

    @Test
    fun aCommentStaysOpenAsTheServerOpenedItUntilItsAuthorEditsIt() {
        val served = comment(1, FIRST_CHAPTER).copy(spoiler = true, edited = true)
        val opened = mapOf(served.rowId to served)

        fun isOpened(shown: MemberCommentResponse): Boolean =
            ProfileCommentsUiState(page = ProfilePage(listOf(shown), opened = opened)).rows.single().opened

        assertEquals(true to false, isOpened(served.copy(likes = 3)) to isOpened(served.copy(edited = false)))
        assertEquals(false to false,
            isOpened(served.copy(body = "Autre texte")) to isOpened(served.copy(gifUrl = "https://gif.test/2.gif")))
    }

    private fun comment(id: Long, chapter: Long, kind: MemberCommentKind = MemberCommentKind.CHAPTER) =
        MemberCommentResponse(
            blockIndex = null, body = "Texte", chapterId = chapter, chapterNumber = chapter.toInt(),
            chapterTitle = "", createdAt = "2026-12-05T12:00:00Z", edited = false, gifPreviewUrl = null,
            gifUrl = null, id = id, kind = kind, likes = 0, mentions = emptyList(), novelCoverUrl = null,
            novelId = 1, novelTitle = "Roman", passageExcerpt = null, reply = false, replyCount = 0,
            spoiler = false, spoilerHidden = false, textHash = null, prevHash = null, nextHash = null,
            chapterRef = null, novelRef = null,
        )
}
