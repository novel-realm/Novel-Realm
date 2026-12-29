package com.novelrealm.mobile.core.designsystem.count

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NamesAndOthersTest {
    @Test
    @Config(qualifiers = "fr")
    fun oneOrTwoNamesAreWrittenAndTheOthersCountedInFrench() {
        assertEquals("Nox", phrase(1, "Nox"))
        assertEquals("Nox et Kaito", phrase(2, "Nox", "Kaito"))
        assertEquals("Nox et 1 autre", phrase(2, "Nox"))
        assertEquals("Nox et 41 autres", phrase(42, "Nox"))
        assertEquals("Nox, Kaito et 1 autre", phrase(3, "Nox", "Kaito", "Mira"))
        assertEquals("Nox, Kaito et 4 autres", phrase(6, "Nox", "Kaito", "Mira"))
    }

    @Test
    @Config(qualifiers = "en")
    fun oneOrTwoNamesAreWrittenAndTheOthersCountedInEnglish() {
        assertEquals("Nox and Kaito", phrase(2, "Nox", "Kaito"))
        assertEquals("Nox and 1 other", phrase(2, "Nox"))
        assertEquals("Nox and 41 others", phrase(42, "Nox"))
        assertEquals("Nox, Kaito and 4 others", phrase(6, "Nox", "Kaito"))
    }

    @Test
    fun bothOfTwoPeopleAreNamedAndPastThemTheFirstAlone() {
        val names = listOf("Nox", "Kaito", "Mira")

        assertEquals(listOf("Nox"), names.pairOrFirst(1))
        assertEquals(listOf("Nox", "Kaito"), names.pairOrFirst(2))
        assertEquals(listOf("Nox"), names.pairOrFirst(3))
    }

    private fun phrase(total: Int, vararg names: String): String =
        namesAndOthers(names.map(UiText::Raw), total).resolve(ApplicationProvider.getApplicationContext<Context>())
}
