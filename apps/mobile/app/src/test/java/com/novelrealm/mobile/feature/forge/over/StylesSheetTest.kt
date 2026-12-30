package com.novelrealm.mobile.feature.forge.over

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.data.card.prints.styles.SavedStyle
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.sheetmotion.rememberSheetExit
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.feature.forge.edit.CardWork
import com.novelrealm.mobile.feature.forge.editor.ForgeShelf
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.panel.BlankTiles
import com.novelrealm.mobile.feature.forge.tile.StyleDesk
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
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
class StylesSheetTest {
    @get:Rule val compose = createComposeRule()

    private val look = CardStyle.GREAT_SKY.look

    @Test
    fun aMemberWithoutAStyleOfTheirOwnSeesOneListWithoutATitle() {
        show(emptyList())

        compose.onNodeWithText("Grand ciel").assertIsDisplayed()
        compose.onNodeWithText("Styles de Novel Realm").assertDoesNotExist()
    }

    @Test
    fun theirOwnStylesComeFirstUnderTheirTitle() {
        show(listOf(kept("Deux moitiés")))

        val mine = compose.onNodeWithText("Deux moitiés").getUnclippedBoundsInRoot()
        val ours = compose.onNodeWithText("Styles de Novel Realm").getUnclippedBoundsInRoot()

        assertTrue(mine.bottom < ours.top)
    }

    @Test
    fun theListLeavesTheBarOfTheRoomInSight() {
        show(List(20) { kept("Style $it") })

        assertTrue(compose.onNodeWithText("Styles").getUnclippedBoundsInRoot().top >= 68.dp)
    }

    private fun kept(name: String) = SavedStyle(name, name, look.copy(style = name))

    private fun show(styles: List<SavedStyle>) {
        val passage = CardPassage("Il remit son chapeau.", 3, "Dracula", null, 9, "The letter")
        val state = ForgeUiState(passage, BlankTiles, work = CardWork(CardDraft(CardRecipe(look))),
            shelf = ForgeShelf(styles))

        compose.setContent { NovelRealmTheme { StylesSheet(StyleDesk(state, {}), rememberSheetExit {}) } }
        compose.waitForIdle()
    }
}
