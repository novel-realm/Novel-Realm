package com.novelrealm.mobile.core.ui.sendto

import com.novelrealm.client.model.PostContentResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.publication.socialPost
import org.junit.Assert.assertEquals
import org.junit.Test

class SendItemTest {
    private val content = PostContentResponse(card = null, media = emptyList(), quoteId = 7,
        quotedText = "La mer\n monte ", rating = null, reviewId = null, reviewText = null, text = null)

    @Test
    fun aPostWithoutAWordOfItsAuthorIsSentAsTheQuoteItCarries() {
        assertEquals("La mer monte" to true, sent(content))
        assertEquals("À lire" to false, sent(content.copy(text = "À lire")))
        assertEquals("Très beau" to false, sent(content.copy(quotedText = null, reviewText = "Très beau")))
    }

    private fun sent(content: PostContentResponse): Pair<String?, Boolean> {
        val post: SocialPostResponse = socialPost(1).copy(content = content)
        val item = SendItem.post(post) as SendItem.Post

        return item.post.excerpt to item.post.quoted
    }
}
