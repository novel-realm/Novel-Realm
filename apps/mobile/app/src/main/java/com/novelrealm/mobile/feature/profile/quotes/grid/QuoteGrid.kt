package com.novelrealm.mobile.feature.profile.quotes.grid

import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.feature.profile.paging.ProfilePager
import com.novelrealm.mobile.feature.profile.quotes.panel.ProfileQuotesUiState
import com.novelrealm.mobile.feature.profile.quotes.panel.QuoteTile
import kotlinx.coroutines.flow.StateFlow

internal class QuoteGrid(
    val state: StateFlow<ProfileQuotesUiState>,
    val change: ((ProfileQuotesUiState) -> ProfileQuotesUiState) -> Unit,
    val saved: ProfilePager<QuoteTile>,
    val published: ProfilePager<QuoteTile>,
) {
    fun markPublished(post: SocialPostResponse) {
        val quote = post.content?.quoteId ?: return

        saved.change { items -> items.map { if (it.quoteId == quote) it.copy(postId = post.id) else it } }
        published.change { items ->
            if (items.any { it.postId == post.id }) items else listOf(QuoteTile.of(post)) + items
        }

        edited()
    }

    fun edited() = change { it.copy(edits = it.edits + 1) }
}
