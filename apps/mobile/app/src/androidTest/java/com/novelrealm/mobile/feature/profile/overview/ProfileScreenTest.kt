package com.novelrealm.mobile.feature.profile.overview

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.client.model.MemberAction
import com.novelrealm.client.model.MemberAudience
import com.novelrealm.client.model.MemberProfileResponse
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.client.model.MemberSummaryResponse
import com.novelrealm.client.model.ProfileTabKind
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProfileScreenTest {
    @get:Rule val compose = createComposeRule()

    private val navigation = ProfileNavigation({}, {}, {}, {}, {})

    @Test
    fun personalSettingsOpenEvenBeforeTheProfileLoads() {
        var opened = false
        compose.setContent {
            NovelRealmTheme {
                ProfileContent(ProfileUiState(), navigation.copy(onSettings = { opened = true }), {})
            }
        }

        compose.onNodeWithContentDescription(appString(R.string.profile_settings_label)).performClick()
        assertTrue(opened)
    }

    @Test
    fun theOwnersTabsAndControlsLeaveTheScreenOnAPrivateVisit() {
        val member = MemberSummaryResponse(avatarUrl = null, bio = "Une bio", followsYou = false, id = 7,
            privateProfile = true, pseudo = "Mira", relation = MemberRelationStatus.SELF)
        val owner = MemberProfileResponse(actions = listOf(MemberAction.EDIT, MemberAction.SETTINGS),
            audience = MemberAudience.OWNER, bannerUrl = null, followerCount = 2, followingCount = 1, member = member,
            muted = false, privateProfile = true, reported = false, sections = emptyList(), sharedShelves = emptyList(),
            showcase = emptyList(), tabs = listOf(ProfileTabKind.QUOTES, ProfileTabKind.ACTIVITY),
            ownerOnlyTabs = emptyList(), accent = null, pinnedPostId = null, memberSince = null, postCount = 3,
            followsYou = false, knownFollowers = emptyList(), knownFollowerCount = 0, blocked = false)
        val profile = mutableStateOf(owner)
        var command: ProfileAction? = null
        compose.setContent {
            NovelRealmTheme {
                ProfileContent(ProfileUiState(profile.value, loading = false), navigation, { command = it })
            }
        }

        compose.onNodeWithContentDescription(appString(R.string.profile_settings_label)).assertHasClickAction()
        compose.onNodeWithContentDescription(appString(R.string.profile_preview_as_member_label)).assertHasClickAction()
        compose.onNodeWithText(appString(R.string.profile_activity_tab_label)).assertExists()

        compose.runOnIdle {
            profile.value = owner.copy(member = member.copy(relation = MemberRelationStatus.REQUESTED, bio = null),
                actions = listOf(MemberAction.CANCEL_REQUEST), audience = MemberAudience.LIMITED, tabs = emptyList(),
                followerCount = null, followingCount = null, postCount = null)
        }

        compose.onNodeWithText(appString(R.string.member_private_profile_title)).assertExists()
        compose.onNodeWithText(appString(R.string.profile_activity_tab_label)).assertDoesNotExist()
        compose.onNodeWithContentDescription(appString(R.string.profile_settings_label)).assertDoesNotExist()
        compose.onNodeWithText(appString(R.string.ui_follow_pending_label)).performClick()
        assertEquals(ProfileAction.Change(MemberCommand.CancelRequest), command)
    }

    private fun appString(resource: Int) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(resource)
}
