package com.novelrealm.mobile.core.ui.card.flight

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class CardSpotsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aCardGoesBackToItsPlaceOnAScreen() {
        compose.setContent { Box(Modifier.size(80.dp, 100.dp).cardSpot("The sea withdrew.")) }

        compose.runOnIdle {
            assertEquals("The sea withdrew.", CardSpots.returning("The sea withdrew.", null)?.words)
            assertNull(CardSpots.returning("The quay was empty.", null))
        }
    }

    @Test
    fun aCardNeverFliesUnderTheDrawerItWasTouchedIn() {
        compose.setContent { Dialog({}) { Box(Modifier.size(80.dp, 100.dp).cardSpot("The sea withdrew.")) } }

        compose.runOnIdle { assertNull(CardSpots.returning("The sea withdrew.", null)) }
    }
}
