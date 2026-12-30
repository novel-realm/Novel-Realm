package com.novelrealm.mobile.core.designsystem.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = "fr-rFR-w360dp-h800dp-port-xxhdpi",
    application = ScreenshotApplication::class)
class NavigationBarLabelTest {
    @get:Rule val screen = ScreenshotRule()

    @Test
    fun allFiveFrenchLabelsStayInsideTheBarAtDoubleFontSize() {
        val labels = listOf("Bibliothèque", "Récents", "Explorer", "Fil", "Profil")
        val items = labels.mapIndexed { index, title -> NavigationDestination(index, title, Icons.Rounded.History) }

        screen.show {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                NavigationBar(NavigationItems(items, 0) {}, windowInsets = WindowInsets(0))
            }
        }

        labels.forEach { title ->
            val label = screen.compose.onNodeWithText(title, useUnmergedTree = true)
            val bounds = label.getUnclippedBoundsInRoot()
            val layouts = mutableListOf<TextLayoutResult>()
            label.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)

            assertTrue("$title at $bounds", bounds.left >= 0.dp && bounds.right <= 360.dp)
            assertFalse(title, layouts.single().isLineEllipsized(0))
        }
    }
}
