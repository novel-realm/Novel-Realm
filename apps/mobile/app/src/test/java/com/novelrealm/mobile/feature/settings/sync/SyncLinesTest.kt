package com.novelrealm.mobile.feature.settings.sync

import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncLinesTest {
    @Test
    fun refusalsWithTheSameTitleHaveOneSearchKeyAndKeepBothReasons() {
        val rows = listOf(
            Preference.Text("River", PreferenceOptions("Invalid chapter")),
            Preference.Text("River", PreferenceOptions("Note too long")),
        )

        val result = rows.forSearch().single()

        assertEquals("River", result.title)
        assertEquals("Invalid chapter Note too long", result.subtitle)
    }
}
