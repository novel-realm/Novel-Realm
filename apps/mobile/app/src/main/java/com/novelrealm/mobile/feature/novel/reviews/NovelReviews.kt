package com.novelrealm.mobile.feature.novel.reviews

import androidx.compose.runtime.Immutable
import com.novelrealm.mobile.core.data.communitypick.AwaitNovelLink
import com.novelrealm.mobile.core.data.link.LinkStanding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The reviews of a novel the server does not know yet: whether a member may ask for them, [askable] once signed in,
 * whether the page waits for the server, [asking], then the server's id of the novel whose reviews [open].
 */
@Immutable
data class ReviewsLink(val askable: Boolean = false, val asking: Boolean = false, val open: Long? = null)

/** Links a novel the server does not know yet when the member taps its reviews, as every community action does. */
internal class NovelReviews(
    private val links: AwaitNovelLink,
    private val scope: CoroutineScope,
    private val onChange: ((ReviewsLink) -> ReviewsLink) -> Unit,
    private val onFailure: (LinkStanding) -> Unit,
) {

    private var ask: Job? = null

    fun ask(novelId: Long) {
        if (ask?.isActive == true) return

        onChange { it.copy(asking = true, open = null) }

        ask = scope.launch {
            val answer = links.await(novelId)
            val serverNovelId = answer.book?.serverNovelId

            onChange { it.copy(asking = false, open = serverNovelId) }

            if (serverNovelId == null) onFailure(answer.standing)
        }
    }

    /** The member left the page: the reviews no longer open over what they do next. The link goes on in its lane. */
    fun leave() {
        ask?.cancel()
        onChange { it.copy(asking = false, open = null) }
    }
}
