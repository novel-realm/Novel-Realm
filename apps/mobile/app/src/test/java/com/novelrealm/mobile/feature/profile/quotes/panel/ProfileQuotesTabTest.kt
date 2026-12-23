package com.novelrealm.mobile.feature.profile.quotes.panel

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.height
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.feature.profile.paging.ProfilePage
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ProfileQuotesTabTest {
    @get:Rule val screen = ScreenshotRule()
    private val compose get() = screen.compose
    private val shown = QuoteTile(41, CardPassage("Une phrase", 1, "Roman", null, 3, "Le départ"), 141, 41,
        saved = false)
    private val veiled = shown.copy(passage = shown.passage.copy(original = ""), spoilerHidden = true)
    private val state = mutableStateOf(ProfileQuotesUiState(page = ProfilePage(listOf(veiled), loading = false,
        revealErrors = mapOf(veiled.id to ApiResult.Error(null, "offline")))))
    private val actions = mutableListOf<ProfileQuotesAction>()

    @Test
    fun aQuoteThatCouldNotBeRevealedSaysWhyUnderItsVeilInEveryFontSize() {
        val size = mutableFloatStateOf(1f)
        val reason = compose.activity.getString(R.string.error_network_unreachable_message)
        val veil = compose.activity.getString(R.string.kit_spoiler_beyond_label)

        screen.show {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, size.floatValue)) {
                ProfileQuotesTab(state.value, { actions += it })
            }
        }

        for (scale in listOf(1f, 1.3f, 2f)) {
            compose.runOnIdle { size.floatValue = scale }

            val label = compose.onNodeWithText(veil, useUnmergedTree = true).assertIsDisplayed()
                .getUnclippedBoundsInRoot()
            val error = compose.onNodeWithText(reason, useUnmergedTree = true).assertIsDisplayed()
                .getUnclippedBoundsInRoot()

            // The tile is alone at the top of the grid: its middle is half of the way down to the reason's last line.
            assertTrue("no overlap at $scale", label.bottom <= error.top)
            assertTrue("half the tile at most at $scale", error.height <= error.bottom / 2)
        }
    }

    @Test
    fun aQuoteWhoseWordsArriveAsksForItsCardAgain() {
        screen.show { ProfileQuotesTab(state.value, { actions += it }) }
        compose.waitForIdle()
        assertEquals(listOf(veiled), prints())

        compose.runOnIdle {
            state.value = ProfileQuotesUiState(page = ProfilePage(listOf(shown), loading = false),
                unprinted = setOf(cardKey(shown, pinned = false)))
        }

        compose.waitForIdle()
        assertEquals(listOf(veiled, shown), prints())
    }

    private fun prints() = actions.filterIsInstance<ProfileQuotesAction.Print>().map { it.tile }
}
