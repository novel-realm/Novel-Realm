package com.novelrealm.mobile.core.designsystem.keyboard

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NrDrawerKeyboardTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun theQuickRowStaysOpenWhileTheDrawerHandsBackTheKeyboard() {
        val held = mutableIntStateOf(800)

        compose.setContent {
            val opening = rememberKeyboardOpening(held.intValue > 0)

            Box(Modifier.testTag("emoji").revealedBy(opening).size(48.dp))
        }

        val row = compose.onNodeWithTag("emoji")

        row.assertHeightIsEqualTo(48.dp)
        compose.runOnIdle { held.intValue = 0 }
        row.assertHeightIsEqualTo(0.dp)
    }
}
