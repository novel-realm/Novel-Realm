package com.novelrealm.mobile.core.ui.sendto

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class QuoteShareContentTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun theDiscOfTheSearchStandsOutOfALightSheet() {
        val search = RuntimeEnvironment.getApplication().getString(R.string.quote_share_search_label)
        var sheet = Color.Unspecified

        compose.setContent {
            NovelRealmTheme {
                val colors = MaterialTheme.colorScheme
                SideEffect { sheet = colors.surfaceContainerHigh }
                Column(Modifier.background(colors.surfaceContainerHigh)) {
                    QuoteShareContent(emptyList(), QuoteShareActions({}, {}, {})) {}
                }
            }
        }

        val cell = compose.onNode(hasText(search) and hasClickAction()).captureToImage().toPixelMap()
        val disc = cell[cell.width / 4, cell.height / 3]

        assertTrue("The disc is $disc on a sheet of $sheet", sheet.luminance() - disc.luminance() > 0.1f)
    }

    @Test
    fun aPrivateCardOffersSearchAndOtherAppsWithoutAFeedAction() {
        val texts = RuntimeEnvironment.getApplication()
        var opened = false

        compose.setContent {
            NovelRealmTheme {
                Column {
                    QuoteShareContent(emptyList(), QuoteShareActions({}, null, { opened = true })) {}
                }
            }
        }

        compose.onNodeWithText(texts.getString(R.string.feed_publish_to_feed_label)).assertDoesNotExist()
        compose.onNodeWithText(texts.getString(R.string.feed_published_view_label)).assertDoesNotExist()
        compose.onNodeWithText(texts.getString(R.string.quote_share_search_label)).assertExists()
        compose.onNodeWithText(texts.getString(R.string.quote_share_other_label)).performClick()

        compose.runOnIdle { assertTrue(opened) }
    }

    @Test
    fun aPublishedQuoteLeadsToItsPostInsteadOfASecondOne() {
        val texts = RuntimeEnvironment.getApplication()
        var opened = 0

        compose.setContent {
            NovelRealmTheme {
                Column {
                    QuoteShareContent(emptyList(), QuoteShareActions({}, feed = { opened++ }, {}, published = true)) {}
                }
            }
        }

        compose.onNodeWithText(texts.getString(R.string.feed_publish_to_feed_label)).assertDoesNotExist()
        compose.onNodeWithText(texts.getString(R.string.feed_published_view_label)).performClick()

        compose.runOnIdle { assertEquals(1, opened) }
    }

    @Test
    @Config(qualifiers = "+w360dp")
    fun theRowStartsAtItsFirstPersonHoweverLateTheyArrive() {
        val names = listOf("Kaito", "Timeloop", "Inkwell", "Nox", "Mira")
        val people = names.mapIndexed { index, name -> Recipient(index.toLong(), name, null) }
        var shown by mutableStateOf(emptyList<Recipient>())

        compose.setContent {
            NovelRealmTheme { Column { QuoteShareContent(shown, QuoteShareActions({}, {}, {})) {} } }
        }

        listOf(people.drop(1), people.dropLast(1)).forEach { arrived ->
            compose.runOnIdle { shown = arrived }

            val name = arrived.first().pseudo
            val start = compose.onNode(hasText(name) and hasClickAction()).getUnclippedBoundsInRoot().left

            assertTrue("$name starts at $start", start >= 0.dp)
        }
    }
}
