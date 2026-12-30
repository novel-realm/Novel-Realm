package com.novelrealm.mobile.core.data.sendto

import com.novelrealm.client.model.PostContentResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.messagecache.withoutProfile
import com.novelrealm.mobile.core.data.publication.socialPost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SendItemTest {
    private val content = PostContentResponse(card = null, media = emptyList(), mentions = emptyList(),
        quoteId = 7,
        quotedText = "La mer\n monte ", rating = null, reviewId = null, reviewText = null, text = null)

    @Test
    fun aPostKeepsItsFeedContentForThePreviewAndPendingBubble() {
        val post: SocialPostResponse = socialPost(1).copy(content = content)
        val item = SendItem.post(post) as SendItem.Post

        assertEquals(post.id, item.post.postId)
        assertEquals(post, item.post.post)
        assertEquals(content.quotedText, item.post.post?.content?.quotedText)
    }

    @Test
    fun closingTheConversationDropsThePeersNestedPostAndPhoto() {
        val shared = (SendItem.post(socialPost(1).copy(content = content)) as SendItem.Post).post
        val closed = shared.withoutProfile(requireNotNull(shared.author).copy(avatarUrl = null))

        assertFalse(closed.available)
        assertNull(closed.post)
        assertNull(closed.author)
        assertEquals(shared.postId, closed.postId)
    }
}
