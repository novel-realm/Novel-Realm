package com.novelrealm.mobile.feature.settings.privacy

import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import org.junit.Assert.assertEquals
import org.junit.Test

class PrivacyScreenTest {
    private val labels = PrivacySettingsLabels("Profile", "Private profile", "Follower-only visibility",
        "View as a member", "Profile visibility", "Profile sections", "Members", "Blocked members", "Muted members")

    @Test
    fun theProfileRowsAppearOnceTheirDataIsKnown() {
        val groups = privacyPreferences(PrivacyUiState(), PrivacyLinks({}, {}, {}, {}, {}), labels)
        val rows = (groups.first() as Preference.Group).items

        assertEquals(listOf(false, false, true), rows.map { it.visible })
        assertEquals(labels.visibility, rows.last().title)
    }

    @Test
    fun eachRestrictionOpensItsOwnList() {
        val opened = mutableListOf<String>()
        val links = PrivacyLinks({}, {}, {}, { opened += "block" }, { opened += "mute" })
        val groups = privacyPreferences(PrivacyUiState(), links, labels)
        val rows = (groups.last() as Preference.Group).items

        rows.forEach { (it as Preference.Text).onClick?.invoke() }

        assertEquals(listOf(labels.blockedMembers, labels.mutedMembers), rows.map { it.title })
        assertEquals(listOf("block", "mute"), opened)
    }
}
