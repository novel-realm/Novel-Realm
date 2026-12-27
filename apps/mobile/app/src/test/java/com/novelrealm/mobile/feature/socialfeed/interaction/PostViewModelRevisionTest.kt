package com.novelrealm.mobile.feature.socialfeed.interaction

import com.novelrealm.client.api.PostCommentApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.discussion.chapterCommentPage
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.testing.unusedApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A post its author edited between the feed and its page, or between two reads of the page. */
internal class PostViewModelRevisionTest : PostViewModelTestBase() {
    private var reads = 0
    private val comments = object : PostCommentApi by unusedApi() {
        override suspend fun list(id: Long, sort: String?, page: Int?, size: Int?, reveal: Boolean?) =
            chapterCommentPage(listOf(chapterComment(40)), requireNotNull(page), 1, 1L).also { reads++ }
    }

    @Test
    fun anEditBetweenTheFeedAndThePostKeepsTheNewSpoilerAndItsDiscussionClosed() {
        val opened = post.copy(spoiler = true)
        val edited = opened.copy(updatedAt = "2026-12-06T14:00:00Z", edited = true,
            content = opened.content?.copy(text = "A new ending"))
        val model = postPage(edited) { edited }

        viewer.preview(opened)
        model.onAction(PostAction.Read(opened.id, true))

        assertEquals(edited.updatedAt, model.uiState.value.post?.updatedAt)
        assertFalse(model.uiState.value.open)
        assertEquals(0, reads)

        model.onAction(PostAction.Unveil)
        assertTrue(model.uiState.value.open)
        assertEquals(1, reads)
    }

    @Test
    fun aRevealAnsweredWithAnotherRevisionRespectsItsReadingGate() {
        val edited = post.copy(updatedAt = "2026-12-06T14:00:00Z", edited = true)
        var listed = post.copy(spoilerHidden = true, content = null)
        val model = postPage(edited) { listed }
        model.onAction(PostAction.Read(post.id, false))

        listed = edited.copy(spoilerHidden = true, content = null)
        model.onAction(PostAction.Read(post.id, true))

        assertEquals(listed, model.uiState.value.post)
        assertEquals(0, reads)

        model.onAction(PostAction.Read(post.id, true))
        assertTrue(model.uiState.value.open)
        assertEquals(1, reads)
    }

    private fun postPage(revealed: SocialPostResponse, listed: () -> SocialPostResponse): PostViewModel {
        val feed = object : SocialFeedApi by unusedApi() {
            override suspend fun post(id: Long, preview: Boolean?) = listed()

            override suspend fun reveal(id: Long) = revealed
        }

        val publications = SocialPublicationRepository(feed, unusedApi(), unusedApi(), unusedApi(), unusedApi())

        return PostViewModel(publications, viewer, postDiscussion(comments, drafts))
    }
}
