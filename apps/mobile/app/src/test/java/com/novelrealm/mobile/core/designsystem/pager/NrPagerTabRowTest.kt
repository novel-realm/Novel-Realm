package com.novelrealm.mobile.core.designsystem.pager

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.novelrealm.mobile.core.designsystem.tabs.CountedTab
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val ACCENT = Color.Magenta
private const val TOLERANCE = 1f

/** The indicator of a tab row lies under the label of the tab shown, whether the row scrolls or shares its width. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class NrPagerTabRowTest {

    @get:Rule
    val compose = createComposeRule()

    private fun show(labels: List<String>, page: Int, scrollable: Boolean) = compose.setContent {
        val pager = rememberPagerState(page) { labels.size }

        Column {
            NrPagerTabRow(NrPagerTabs(labels.map { CountedTab(it) }, pager, ACCENT, quiet = true,
                scrollable = scrollable))
            HorizontalPager(pager) {}
        }
    }

    /** The columns the indicator is painted on, the only accent of a quiet row. */
    private fun indicator(): Pair<Float, Float> {
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        val painted = (0 until pixels.width).filter { x -> (0 until pixels.height).any { pixels[x, it] == ACCENT } }

        return painted.first().toFloat() to painted.last() + 1f
    }

    private fun label(text: String): Pair<Float, Float> {
        val node: SemanticsNodeInteraction = compose.onNodeWithText(text, useUnmergedTree = true)

        return node.fetchSemanticsNode().boundsInRoot.let { it.left to it.right }
    }

    private fun assertUnder(text: String) {
        val (left, right) = label(text)
        val (from, to) = indicator()

        assertEquals(left, from, TOLERANCE)
        assertEquals(right, to, TOLERANCE)
    }

    @Test
    fun theIndicatorOfAFewTabsAtTheWidthOfTheirLabelsLiesUnderTheOneShown() {
        show(listOf("Nouveautés", "Historique"), page = 1, scrollable = true)

        assertUnder("Historique")
    }

    @Test
    fun theIndicatorOfManyTabsLiesUnderTheOneShown() {
        show(listOf("Publications", "Réponses", "Avis", "Bibliothèque"), page = 0, scrollable = false)

        assertUnder("Publications")
    }

    @Test
    fun theIndicatorOfTabsSharingTheWidthLiesUnderTheOneShown() {
        show(listOf("Pour toi", "Abonnements"), page = 1, scrollable = false)

        assertUnder("Abonnements")
    }
}
