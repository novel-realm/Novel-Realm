package com.novelrealm.mobile.core.data.profile

import com.novelrealm.client.api.MemberCommentsApi
import com.novelrealm.client.api.MemberProfileApi
import com.novelrealm.client.api.MemberStatsApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.model.MemberCommentKind
import com.novelrealm.client.model.PinnedPostRequest
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.StatsPeriod
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.network.safeApiCall
import kotlinx.coroutines.flow.Flow

/**
 * What the tabs of a profile list: the member's publications by kind, their comments and their reading stats; and,
 * for the owner, the publication pinned first.
 */
class ProfileContentRepository(
    private val feed: SocialFeedApi,
    private val publications: SocialPublicationRepository,
    private val comments: MemberCommentsApi,
    private val stats: MemberStatsApi,
    private val profiles: MemberProfileApi,
) {
    /** The posts of a member; in a [preview], the owner reads them as a member who does not follow them. */
    suspend fun posts(memberId: Long, kinds: List<SocialPostKind>, cursor: String?, preview: Boolean = false) =
        safeApiCall { feed.memberPosts(memberId, cursor, kind = kinds, preview = preview) }

    /**
     * One published quote with the card a profile shows, the one its author gives it today where the Fil keeps that of
     * the day it was published, and with the rights [posts] reads the others with.
     */
    suspend fun quote(postId: Long, preview: Boolean = false) = safeApiCall { feed.profileQuote(postId, preview) }

    suspend fun revealQuote(postId: Long) = safeApiCall { feed.profileQuote(postId, reveal = true) }

    suspend fun revealPost(postId: Long) = safeApiCall { feed.reveal(postId) }

    /** What happens to a post anywhere in the app, from now on. */
    val changes: Flow<PostChange> get() = publications.changes

    suspend fun withdraw(postId: Long) = publications.withdrawPost(postId)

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
