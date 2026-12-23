package com.novelrealm.mobile.core.designsystem.appbar

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTextInput
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class SearchToolbarOptionsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun lettersKeepTheirOrderWhenTheScreenGivesTheQueryBackLate() {
        val shown = mutableStateOf<String?>("")
        val asked = mutableListOf<String?>()

        compose.setContent {
            NovelRealmTheme { SearchToolbar(shown.value, { asked += it }) }
        }

        val field = compose.onNode(hasSetTextAction())

        "gamma".forEachIndexed { index, letter ->
            field.performTextInput(letter.toString())
            compose.runOnIdle { shown.value = asked[(index - 1).coerceAtLeast(0)] }
        }

        compose.runOnIdle { shown.value = asked.last() }

        field.assertTextEquals("gamma")
        assertEquals("gamma", shown.value)
    }
}
