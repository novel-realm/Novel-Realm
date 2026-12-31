package com.novelrealm.mobile.feature.settings.about

import com.novelrealm.mobile.core.ui.date.CalendarDateFormat
import java.time.format.DateTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AboutScreenTest {
    @Test
    fun theInstalledReleaseUsesTheChosenFormatAndItsOwnTag() {
        val version = InstalledVersion("1.15.0", "2026-12-27")
        val system = DateTimeFormatter.ISO_LOCAL_DATE

        assertEquals("1.15.0 (27/12/2026)", version.label(CalendarDateFormat.NUMERIC.formatter(system)))
        assertEquals("1.15.0 (2026-12-27)", version.label(CalendarDateFormat.SYSTEM.formatter(system)))
        assertEquals("https://github.com/novel-realm/Novel-Realm/releases/tag/v1.15.0", version.notesUrl)
    }

    @Test
    fun aDevelopmentBuildHasNeitherADateNorReleaseNotes() {
        val version = InstalledVersion("dev", "")

        assertEquals("dev", version.label(DateTimeFormatter.ISO_LOCAL_DATE))
        assertNull(version.notesUrl)
    }
}
