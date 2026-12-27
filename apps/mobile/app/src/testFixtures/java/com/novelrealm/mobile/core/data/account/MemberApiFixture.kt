package com.novelrealm.mobile.core.data.account

import com.novelrealm.client.api.MemberAlertsApi
import com.novelrealm.client.api.MemberFollowApi
import com.novelrealm.client.api.MemberProfileApi
import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.MemberSuggestionApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.model.CursorPageResponseMemberSuggestionResponse
import com.novelrealm.client.model.CursorPageResponseMemberSummaryResponse
import com.novelrealm.client.model.FollowAlerts
import com.novelrealm.client.model.MemberAlertsRequest
import com.novelrealm.client.model.MemberAction
import com.novelrealm.client.model.MemberAudience
import com.novelrealm.client.model.MemberFollowResponse
import com.novelrealm.client.model.MemberProfileResponse
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.client.model.MemberSection
import com.novelrealm.client.model.MemberSuggestionResponse
import com.novelrealm.client.model.MemberSummaryResponse
import com.novelrealm.client.model.ProfileTabKind
import com.novelrealm.client.model.ShowcaseNovelResponse
import com.novelrealm.client.model.SocialPreferencesRequest
import com.novelrealm.client.model.SocialPreferencesResponse
import com.novelrealm.client.model.SocialReportRequest
import com.novelrealm.client.model.SpoilerMode
import com.novelrealm.client.model.Target as ReportKind
import com.novelrealm.mobile.core.data.profile.MemberAlertsRepository
import com.novelrealm.mobile.testing.unusedApi

const val MEMBER_ID = 7L

class MemberApiFixture(forgetRecent: (Long) -> Unit = {}) {
    var relation = MemberRelationStatus.NONE
    var alerts = FollowAlerts.POSTS
    var onAlerts: suspend (Long, FollowAlerts) -> Unit = { _, _ -> }
    val memberAlerts = MemberAlertsRepository(object : MemberAlertsApi {
        override suspend fun update(memberId: Long, memberAlertsRequest: MemberAlertsRequest): MemberFollowResponse {
            onAlerts(memberId, memberAlertsRequest.alerts)
            alerts = memberAlertsRequest.alerts

            return MemberFollowResponse(relation, alerts)
        }
    })

    var audience = MemberAudience.MEMBERS
    var failure: Exception? = null
    var followFailure: Exception? = null
    var privateAccount = false
    var writes = 0
    var muted = false
    var muteFailure: Exception? = null
    var blocked = false
    var blockFailure: Exception? = null
    var unblockFailure: Exception? = null
    var reportFailure: Exception? = null
    val reportedPostComments = mutableListOf<Long>()
    private val reported = mutableSetOf<Long>()
    var showcase = emptyList<ShowcaseNovelResponse>()
    var preferenceFailure: Exception? = null
    val preferenceWrites = mutableListOf<SocialPreferencesRequest>()

    /** The members as the reader [MEMBER_ID] signed in on this device sees them, their own id known at sign-in. */
    val signedInMembers by lazy { MemberRepository(profiles, unusedApi<SocialFeedApi>()) { MEMBER_ID } }

    val reads = mutableListOf<Pair<Long, Boolean>>()
    val searches = mutableListOf<Pair<String, String?>>()
    val reader get() = MemberSummaryResponse(avatarUrl = null, bio = "Une bio", followsYou = false, id = MEMBER_ID,
        muted = muted, privateProfile = privateAccount, pseudo = "Noé", relation = relation,
        alerts = alerts.takeIf { relation == MemberRelationStatus.FOLLOWING })
    var suggested = emptyList<MemberSuggestionResponse>()
    val dismissals = mutableListOf<Pair<Long, Boolean>>()
    var suggestionPage: suspend (String?) -> CursorPageResponseMemberSuggestionResponse =
        { CursorPageResponseMemberSuggestionResponse(suggested, null) }

    var searchPage: suspend (String, String?) -> CursorPageResponseMemberSummaryResponse =
        { _, _ -> CursorPageResponseMemberSummaryResponse(listOf(reader), null) }

    var mutedPage: suspend (String?) -> CursorPageResponseMemberSummaryResponse = {
        CursorPageResponseMemberSummaryResponse(listOf(reader).filter { muted && !blocked }, null)
    }

    private val visitorActions get() = listOf(MemberAction.FOLLOW, MemberAction.BLOCK,
        if (muted) MemberAction.UNMUTE else MemberAction.MUTE)

    /** A member stays open to a report after a block, until one waits for its review. */
    private fun actions(id: Long): List<MemberAction> =
        visitorActions.takeUnless { blocked }.orEmpty() + listOf(MemberAction.REPORT).filter { id !in reported }

    private val profiles = object : MemberProfileApi by unusedApi() {
        override suspend fun profile(id: Long, preview: Boolean?): MemberProfileResponse {
            reads += id to (preview == true)
            failure?.let { throw it }

            val limited = blocked || (privateAccount && relation != MemberRelationStatus.FOLLOWING)

            return MemberProfileResponse(
                actions = actions(id),
                audience = if (limited) MemberAudience.LIMITED else audience,
                bannerUrl = null, followerCount = if (limited) null else writes.toLong(), followingCount = null,
                member = reader.copy(bio = reader.bio.takeUnless { limited }), muted = muted, reported = id in reported,
                privateProfile = privateAccount,
                sections = if (limited) emptyList() else listOf(MemberSection.OVERVIEW),
                sharedShelves = emptyList(), showcase = showcase,
                tabs = if (limited) emptyList() else listOf(ProfileTabKind.QUOTES, ProfileTabKind.ACTIVITY),
                ownerOnlyTabs = emptyList(), accent = null, pinnedPostId = null, memberSince = null,
                postCount = if (limited) null else 0L, followsYou = false, knownFollowers = emptyList(),
                knownFollowerCount = 0L, blocked = blocked,
            )
        }

        override suspend fun updatePreferences(
            socialPreferencesRequest: SocialPreferencesRequest,
        ): SocialPreferencesResponse {
            preferenceWrites += socialPreferencesRequest
            preferenceFailure?.let { throw it }

            val books = socialPreferencesRequest.showcaseNovelIds.orEmpty()

            return SocialPreferencesResponse(privateProfile = false, shareLibrary = false, sharedShelfIds = emptyList(),
                showcaseNovelIds = books, showComments = socialPreferencesRequest.showComments == true,
                showStats = socialPreferencesRequest.showStats == true,
                accent = socialPreferencesRequest.accent?.takeIf { it.isNotEmpty() }, pinnedPostId = null,
                spoilers = socialPreferencesRequest.spoilers ?: SpoilerMode.READING)
        }
    }

    private val follows = object : MemberFollowApi by unusedApi() {
        override suspend fun follow(memberId: Long): MemberFollowResponse {
            followFailure?.let { throw it }
            writes++
            relation = if (privateAccount) MemberRelationStatus.REQUESTED else MemberRelationStatus.FOLLOWING

            return MemberFollowResponse(relation)
        }

        override suspend fun unfollow(memberId: Long) {
            writes++
            relation = MemberRelationStatus.NONE
        }

        override suspend fun search(q: String, cursor: String?, limit: Int?): CursorPageResponseMemberSummaryResponse {
            searches += q to cursor

            return searchPage(q, cursor)
        }

        override suspend fun following(id: Long, q: String?, cursor: String?, limit: Int?):
            CursorPageResponseMemberSummaryResponse {
            val members = if (relation == MemberRelationStatus.FOLLOWING) listOf(reader) else emptyList()

            return CursorPageResponseMemberSummaryResponse(members, null)
        }
    }

    private val safety = object : MemberSafetyApi by unusedApi() {
        override suspend fun mute(memberId: Long) {
            muted = true
            muteFailure?.let { throw it }
        }

        override suspend fun unmute(memberId: Long) { muted = false }

        override suspend fun block(memberId: Long) {
            blockFailure?.let { throw it }
            blocked = true
            relation = MemberRelationStatus.NONE
        }

        override suspend fun unblock(memberId: Long) {
            unblockFailure?.let { throw it }
            blocked = false
        }

        override suspend fun blocks(cursor: String?, limit: Int?) =
            CursorPageResponseMemberSummaryResponse(listOf(reader).filter { blocked }, null)

        override suspend fun mutes(cursor: String?, limit: Int?) = mutedPage(cursor)

        override suspend fun reportMember(id: Long, socialReportRequest: SocialReportRequest) {
            reportFailure?.let { throw it }
            reported.add(id)
        }

        override suspend fun reportPostComment(id: Long, socialReportRequest: SocialReportRequest) {
            reportFailure?.let { throw it }
            reportedPostComments += id
        }

        override suspend fun reportContribution(kind: ReportKind, id: Long, socialReportRequest: SocialReportRequest) {
            reportFailure?.let { throw it }
        }
    }

    private val suggestions = object : MemberSuggestionApi by unusedApi() {
        override suspend fun suggestions(cursor: String?, limit: Int?) = suggestionPage(cursor)

        override suspend fun similar(id: Long, limit: Int?) = suggested

        override suspend fun dismiss(memberId: Long) {
            dismissals += memberId to true
        }

        override suspend fun restore(memberId: Long) {
            dismissals += memberId to false
        }
    }

    val members = MemberRepository(profiles, unusedApi<SocialFeedApi>())
    val relationships = RelationshipRepository(follows, safety, suggestions, forgetRecent)
}
