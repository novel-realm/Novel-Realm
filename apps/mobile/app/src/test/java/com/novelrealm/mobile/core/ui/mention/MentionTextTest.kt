package com.novelrealm.mobile.core.ui.mention

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextStyle
import com.novelrealm.client.model.MentionResponse
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val ADA = 7L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class MentionTextTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun aTapOnAMentionOpensTheMemberAndALongPressHoldsTheMessage() {
        val opened = mutableListOf<Long>()
        var holds = 0

        compose.setContent {
            NovelRealmTheme {
                val text = MentionedText("@Ada", listOf(MentionResponse(handle = "Ada", pseudo = "Ada", userId = ADA)))

                MentionText(text, MentionStyle(TextStyle()),
                    gestures = MentionGestures(opened::add) { holds++ })
            }
        }

        val text = compose.onNodeWithText("@Ada")

        text.performTouchInput { longClick(center) }
        compose.runOnIdle { assertEquals(emptyList<Long>() to 1, opened to holds) }

        text.performTouchInput { click(Offset(width / 2f, height / 2f)) }
        compose.runOnIdle { assertEquals(listOf(ADA) to 1, opened to holds) }
    }
}
