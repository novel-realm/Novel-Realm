package com.novelrealm.mobile.core.data.profile

import com.novelrealm.client.api.MemberCommentsApi
import com.novelrealm.client.api.MemberProfileApi
import com.novelrealm.client.api.MemberStatsApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.model.MemberCommentKind
import com.novelrealm.client.model.PinnedPostRequest
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.StatsPeriod
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.network.safeApiCall
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance

/**
 * What the tabs of a profile list: the member's publications by kind, their comments and their reading stats; and,
 * for the owner, the publication pinned first and the posts the outbox sends while the profile is open.
 */
class ProfileContentRepository(
    private val feed: SocialFeedApi,
    private val publications: SocialPublicationRepository,
    private val comments: MemberCommentsApi,
    private val stats: MemberStatsApi,
    private val profiles: MemberProfileApi,
    private val outbox: PostOutboxRepository,
) {
    /** The posts sent from now on; the one sent before the profile opened is already in its lists. */
    val sentPosts: Flow<SocialPostResponse> get() = outbox.sent

    suspend fun posts(memberId: Long, kinds: List<SocialPostKind>, cursor: String?) =
        safeApiCall { feed.memberPosts(memberId, cursor, kind = kinds) }

    suspend fun post(postId: Long) = safeApiCall { feed.post(postId) }

    suspend fun revealPost(postId: Long) = safeApiCall { feed.reveal(postId) }

    val removals: Flow<PostChange.Removal> = publications.changes.filterIsInstance<PostChange.Removal>()
    val visibility: Flow<PostChange.Visibility> = publications.changes.filterIsInstance<PostChange.Visibility>()

    suspend fun withdraw(postId: Long) = publications.withdrawPost(postId)

    fun quoteDeleted(quoteId: Long) = publications.announce(PostChange.Detached(SocialPostKind.QUOTE, quoteId))

    suspend fun pin(postId: Long) = safeApiCall { profiles.pin(PinnedPostRequest(postId)) }

    suspend fun unpin() = safeApiCall { profiles.unpin() }

    suspend fun comments(memberId: Long, preview: Boolean, cursor: String?) =
        safeApiCall { comments.comments(memberId, cursor, preview = preview) }

    suspend fun revealComment(memberId: Long, kind: MemberCommentKind, commentId: Long) =
        safeApiCall { comments.reveal(memberId, kind, commentId) }

    suspend fun stats(memberId: Long, query: StatsQuery) =
        safeApiCall { stats.stats(memberId, query.period, query.zone, query.preview) }
}

data class StatsQuery(val period: StatsPeriod, val zone: String, val preview: Boolean)
