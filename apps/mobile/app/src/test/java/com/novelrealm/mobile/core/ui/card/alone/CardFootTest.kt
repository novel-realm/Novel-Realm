package com.novelrealm.mobile.core.ui.card.alone

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Style
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillSize
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class, qualifiers = "fr-rFR-w360dp-h360dp-xhdpi")
class CardFootTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun eachLargeActionCanBeReadInFullInAShortWindow() {
        val edit = NrPillSpec("Personnaliser", NrPillStyle.Glass, size = NrPillSize.Action, icon = Icons.Outlined.Style)

        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                NovelRealmTheme {
                    CardFoot(CardExits({}, {})) { place -> NrPillButton(edit, {}, place) }
                }
            }
        }

        for (label in listOf(edit.label, "Partager", "Télécharger")) {
            val button = compose.onNodeWithText(label)
            val layouts = mutableListOf<TextLayoutResult>()
            val text = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()

            text.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)

            val result = layouts.single()

            assertEquals(label.length, result.getLineEnd(result.lineCount - 1, visibleEnd = true))
            button.performScrollTo().assertIsDisplayed()
        }
    }
}
