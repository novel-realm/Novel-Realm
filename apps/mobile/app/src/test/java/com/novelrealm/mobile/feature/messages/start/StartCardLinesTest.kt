package com.novelrealm.mobile.feature.messages.start

import com.novelrealm.client.model.CommonNovel
import com.novelrealm.client.model.CommonNovelsResponse
import com.novelrealm.client.model.MemberAudience
import com.novelrealm.client.model.MemberProfileResponse
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.client.model.MemberSummaryResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class StartCardLinesTest {
    private val profile = MemberProfileResponse(actions = emptyList(), audience = MemberAudience.MEMBERS,
        bannerUrl = null, followerCount = 12, followingCount = 0, member = MemberSummaryResponse(avatarUrl = null,
            bio = null, followsYou = false, id = 1, privateProfile = false, pseudo = "Tomas",
            relation = MemberRelationStatus.FOLLOWING), muted = false, privateProfile = false, reported = false,
        sections = emptyList(), sharedShelves = emptyList(), showcase = emptyList(), tabs = emptyList(),
        ownerOnlyTabs = emptyList(), accent = null, pinnedPostId = null, memberSince = "2026-11-03T10:00:00Z",
        postCount = 0, followsYou = false, knownFollowers = emptyList(), knownFollowerCount = 0,
        blocked = false)

    private fun common(count: Long, vararg titles: String) =
        CommonNovelsResponse(count,
            titles.mapIndexed { index, title -> CommonNovel(null, index.toLong(), null, title) })

    @Test
    fun theContextLineJoinsTheRelationTheFollowersAndTheSince() {
        assertEquals(listOf(UiText.Resource(R.string.messages_start_following),
            UiText.Plural(R.plurals.messages_start_followers, 12), UiText.Resource(R.string.messages_start_since,
                listOf("nov. 2026"))), startContext(profile, ZoneOffset.UTC, Locale.FRENCH))
        assertEquals(listOf(UiText.Resource(R.string.messages_start_mutual_follow),
            UiText.Plural(R.plurals.messages_start_followers, 1)), startContext(profile.copy(followsYou = true,
            followerCount = 1,
            memberSince = null), ZoneOffset.UTC, Locale.FRENCH))
        assertEquals(emptyList<UiText>(), startContext(profile.copy(followerCount = null, memberSince = null,
            member = profile.member.copy(relation = MemberRelationStatus.NONE)), ZoneOffset.UTC, Locale.FRENCH))
    }

    @Test
    fun theNovelsInCommonAreCountedThenNamed() {
        assertEquals(UiText.Plural(R.plurals.messages_start_common_novels, 1), commonCount(1))
        assertEquals(UiText.Plural(R.plurals.messages_start_common_novels, 3), commonCount(3))
        assertEquals(UiText.Raw("Dune"), commonTitles(common(1, "Dune")))
        assertEquals(UiText.Resource(R.string.common_names_pair, listOf(UiText.Raw("Dune"), UiText.Raw("Hyperion"))),
            commonTitles(common(2, "Dune", "Hyperion")))
        assertEquals(UiText.Plural(R.plurals.common_names_pair_and_others, 5,
            listOf(UiText.Raw("Dune"), UiText.Raw("Hyperion"), 5)),
            commonTitles(common(7, "Dune", "Hyperion", "Solaris")))
    }
}
