package com.novelrealm.mobile.app.shell

import com.novelrealm.mobile.R
import com.novelrealm.mobile.feature.profile.overview.ProfileRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TopLevelDestinationTest {

    @Test
    fun theBarListsTheFiveTabsWithProfilAfterFil() {
        val labels = TopLevelDestination.entries.map { it.label }

        assertEquals(listOf(R.string.common_library_title, R.string.common_recents_title,
            R.string.common_explore_title, R.string.common_feed_title, R.string.common_profile_title), labels)
    }

    @Test
    fun theProfilTabShowsTheOwnProfile() {
        assertEquals(ProfileRoute, TopLevelDestination.Profile.route)
    }

    @Test
    fun tappingProfilFromAnotherTabSwitchesToIt() {
        val move = tabMove(TopLevelDestination.Feed, TopLevelDestination.Profile)

        assertEquals(TabMove.Switch, move)
    }

    @Test
    fun tappingProfilAgainScrollsTheProfileToItsTop() {
        val move = tabMove(TopLevelDestination.Profile, TopLevelDestination.Profile)

        assertEquals(TabMove.ScrollToTop, move)
    }

    @Test
    fun goingFromOneTabToAnotherSwitchesTab() {
        assertTrue(switchesTab(TopLevelDestination.Library, TopLevelDestination.Recents))
    }

    @Test
    fun aScreenPushedInsideATabIsNoSwitchOfTab() {
        assertFalse(switchesTab(TopLevelDestination.Feed, TopLevelDestination.Feed))
        assertFalse(switchesTab(TopLevelDestination.Library, null))
    }

    @Test
    fun recentsCountsTheNewChaptersAndExplorerTheExtensionsToUpdate() {
        val style = ShellBarStyle(updates = 4, extensions = 2)

        val counts = TopLevelDestination.entries.associateWith { badgeCount(it, style) }.filterValues { it != 0L }

        assertEquals(mapOf(TopLevelDestination.Recents to 4L, TopLevelDestination.Explore to 2L), counts)
    }
}
