package com.novelrealm.mobile.feature.messages.bubble

import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShareCardTest {
    private val post = MessagePostResponse(postId = 9, available = true, author = null, excerpt = "Relu « deux fois »",
        thumbnailUrl = null, bookTitle = null, spoilerHidden = false, spoiler = false)

    @Test
    fun aSharedQuoteTakesTheMarksOfTheLanguageAndTheWordsOfAnAuthorStayAsTheyAre() {
        assertEquals(UiText.Raw("Relu « deux fois »"), post.words())
        assertNull(post.copy(excerpt = null, quoted = true).words())

        listOf("« La mer monte »", "La mer monte").forEach { excerpt ->
            assertEquals(UiText.Resource(R.string.messages_send_quote_preview, listOf("La mer monte")),
                post.copy(excerpt = excerpt, quoted = true).words())
        }

        assertEquals(UiText.Resource(R.string.messages_send_quote_preview, listOf("La mer…")),
            post.copy(excerpt = "« La mer…", quoted = true).words())
    }
}
