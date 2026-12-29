package com.novelrealm.mobile.feature.messages.sharing

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.mobile.core.designsystem.sheetmotion.rememberSheetExit
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class, qualifiers = "w640dp-h320dp-land")
class AttachSheetTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun aLandscapePhoneOffersTheLastAttachmentWithoutDraggingTheSheet() {
        var opened = false

        compose.setContent { NovelRealmTheme { AttachSheet(true, { opened = it == null }, rememberSheetExit {}) } }

        compose.onNodeWithText("GIF").assertIsDisplayed().performClick()

        compose.runOnIdle { assertTrue(opened) }
    }
}
