package com.novelrealm.mobile.feature.profile.header

import com.novelrealm.client.model.MemberAction
import com.novelrealm.client.model.MemberAudience
import com.novelrealm.client.model.MemberProfileResponse
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.client.model.MemberSummaryResponse
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.ui.profilecard.FollowRelation
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileButtonsTest {
    private fun profile(action: MemberAction, followsYou: Boolean = false) =
        MemberProfileResponse(actions = listOf(action), audience = MemberAudience.MEMBERS, bannerUrl = null,
            followerCount = 0, followingCount = 0, member = MemberSummaryResponse(avatarUrl = null,
                bio = null, followsYou = followsYou, id = 2, privateProfile = false, pseudo = "Noé",
                relation = MemberRelationStatus.NONE), muted = false, privateProfile = false, reported = false,
            sections = emptyList(), sharedShelves = emptyList(), showcase = emptyList(), tabs = emptyList(),
            ownerOnlyTabs = emptyList(), accent = null, pinnedPostId = null, memberSince = null, postCount = 0,
            followsYou = followsYou, knownFollowers = emptyList(), knownFollowerCount = 0, blocked = false)

    @Test
    fun aMemberWhoFollowsTheVisitorHasTheSameShortProfileButton() {
        assertEquals(FollowRelation.None,
            relation(profile(MemberAction.FOLLOW, followsYou = true), MemberCommand.Follow))
        assertEquals(FollowRelation.Request,
            relation(profile(MemberAction.REQUEST_FOLLOW, followsYou = true), MemberCommand.Follow))
    }

    @Test
    fun theRelationFollowsTheCommandAndThePrivacyOfTheProfile() {
        assertEquals(FollowRelation.None, relation(profile(MemberAction.FOLLOW), MemberCommand.Follow))
        assertEquals(FollowRelation.Request, relation(profile(MemberAction.REQUEST_FOLLOW), MemberCommand.Follow))
        assertEquals(FollowRelation.Pending,
            relation(profile(MemberAction.CANCEL_REQUEST, followsYou = true), MemberCommand.CancelRequest))
        assertEquals(FollowRelation.Following,
            relation(profile(MemberAction.UNFOLLOW, followsYou = true), MemberCommand.Unfollow))
    }
}
