package com.novelrealm.mobile.feature.reader.passage.thread

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.novelrealm.mobile.core.designsystem.sheetmotion.rememberSheetExit
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = "fr-rFR-w320dp-h568dp-port-xhdpi",
    application = ScreenshotApplication::class)
class ThreadSheetHeaderTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun largeTextKeepsTheCountAndBothActionsInTheParagraphHeading() {
        compose.setContent {
            val large = Density(LocalDensity.current.density, 2f)
            CompositionLocalProvider(LocalDensity provides large) {
                NovelRealmTheme { ThreadSheetHeader(5, true, rememberSheetExit {}) {} }
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        val node = compose.onNodeWithText("Commentaires · 5").fetchSemanticsNode()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)

        val heading = layouts.single()

        assertFalse(heading.isLineEllipsized(heading.lineCount - 1))
        assertEquals(heading.layoutInput.text.length, heading.getLineEnd(heading.lineCount - 1))
        assertEquals(0, heading.getLineForOffset("Commentaires".lastIndex))
        compose.onNodeWithContentDescription("Citer le passage").assertIsDisplayed()
        compose.onNodeWithContentDescription("Fermer").assertIsDisplayed()
    }
}
