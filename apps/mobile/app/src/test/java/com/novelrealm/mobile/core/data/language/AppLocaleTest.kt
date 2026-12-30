package com.novelrealm.mobile.core.data.language

import android.content.Context
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.novel.chapterCountLabel
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], qualifiers = "fr", application = ScreenshotApplication::class)
class AppLocaleTest {
    private val initial = Locale.getDefault()

    @After
    fun restoreDefault() {
        Locale.setDefault(initial)
    }

    @Test
    @Config(sdk = [32, 36], qualifiers = "b+id+ID")
    fun fallbackEnglishUsesEnglishQuantitiesOnAnIndonesianPhone() {
        val context: Context = RuntimeEnvironment.getApplication()
        val localized = AppLocale.wrap(context)

        assertEquals("1 chapter", chapterCountLabel(1).resolve(localized))
        assertEquals("2 chapters", chapterCountLabel(2).resolve(localized))
        assertEquals("1 follower", LocalizedContext(context).resources.getQuantityString(
            R.plurals.messages_start_followers, 1, 1))
        assertEquals(null, AppLocale.chosen(context))
    }

    @Test
    fun goingBackToTheSystemLanguageBelowAndroid13ResetsTheDefaultLocale() {
        val context: Context = RuntimeEnvironment.getApplication()

        AppLocale.choose(context, "en")
        AppLocale.applyDefault(context)
        assertEquals("en", Locale.getDefault().language)

        AppLocale.choose(context, null)
        AppLocale.wrap(context)
        assertEquals("fr", Locale.getDefault().language)
    }
}
