package com.novelrealm.mobile.feature.settings.privacy

import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import org.junit.Assert.assertEquals
import org.junit.Test

class PrivacyScreenTest {
    private val labels = PrivacySettingsLabels("Profile", "Private profile", "Follower-only visibility",
        "View as a member", "Profile visibility", "Profile sections", "Members", "Blocked members", "Muted members",
        "Messages", "Direct messages", "Audience and previews")

    @Test
    fun theProfileRowsAppearOnceTheirDataIsKnown() {
        val groups = privacyPreferences(PrivacyUiState(), PrivacyLinks({}, {}, {}, {}, {}, {}), labels)
        val rows = (groups.first() as Preference.Group).items

        assertEquals(listOf(false, false, true), rows.map { it.visible })
        assertEquals(labels.visibility, rows.last().title)
    }

    @Test
    fun eachRestrictionOpensItsOwnList() {
        val opened = mutableListOf<String>()
        val links = PrivacyLinks({}, {}, {}, { opened += "block" }, { opened += "mute" },
            { opened += "messages" })
        val groups = privacyPreferences(PrivacyUiState(), links, labels)
        val rows = (groups[1] as Preference.Group).items

        rows.forEach { (it as Preference.Text).onClick?.invoke() }

        assertEquals(listOf(labels.blockedMembers, labels.mutedMembers), rows.map { it.title })

        val messages = (groups.last() as Preference.Group).items.single() as Preference.Text

        messages.onClick?.invoke()

        assertEquals(labels.direct, messages.title)
        assertEquals(listOf("block", "mute", "messages"), opened)
    }
}
