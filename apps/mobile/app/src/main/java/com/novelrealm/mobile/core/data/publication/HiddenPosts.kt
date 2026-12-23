package com.novelrealm.mobile.core.data.publication

import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.session.AccountKey
import com.novelrealm.mobile.core.data.session.SessionScoped
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The posts hidden from their page, which closes: the screen the member comes back to offers « Annuler » for them. */
internal class HiddenPosts : SessionScoped {
    private val pending = MutableStateFlow<List<SocialPostResponse>>(emptyList())
    val entries = pending.asStateFlow()

    fun offer(post: SocialPostResponse) = pending.update { it + post }

    fun settle(post: SocialPostResponse) = pending.update { posts -> posts.filterNot { it.id == post.id } }

    override fun onSessionStarted(account: AccountKey) = onSessionEnded()

    override fun onSessionEnded() {
        pending.value = emptyList()
    }
}
