package com.novelrealm.mobile.feature.forge.tab

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.novelrealm.mobile.core.data.card.prints.styles.SavedStyle
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.feature.forge.edit.CardWork
import com.novelrealm.mobile.feature.forge.editor.ForgeShelf
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.panel.BlankTiles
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class StyleTabTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun theRowShowsTheRingOnThePersonalStyleChosen() {
        val look = CardStyle.GREAT_SKY.look
        val sentence = "Nobody pays the ferryman twice: the river remembers every face it carried. ".repeat(3)
        val state = ForgeUiState(CardPassage(sentence, 3, "Tides", null, 9, "The quay"), BlankTiles,
            work = CardWork(CardDraft(CardRecipe(look.copy(style = "a")))),
            shelf = ForgeShelf(listOf(SavedStyle("a", "Deux moitiés", look.copy(style = "a")))))

        compose.setContent { NovelRealmTheme { Column { StyleTab(state) {} } } }

        compose.onNodeWithText("Deux moitiés").assertIsDisplayed().assertIsSelected()
    }

    @Test
    fun theDieStaysInPlaceOnOpeningAndBetweenRolls() {
        val sentence = "Nobody pays the ferryman twice: the river remembers every face it carried. ".repeat(3)
        val passage = CardPassage(sentence, 3, "Tides", "cover", 9, "The quay")
        var state by mutableStateOf(ForgeUiState(passage, BlankTiles))

        compose.setContent { NovelRealmTheme { Column { StyleTab(state) {} } } }

        val die = compose.onNodeWithText("Mélanger")
        val start = die.getUnclippedBoundsInRoot()

        for (style in listOf(CardStyle.BOOK, CardStyle.PAGE, CardStyle.GREAT_SKY)) {
            compose.runOnIdle { state = state.copy(work = CardWork(CardDraft(CardRecipe(style.look)))) }

            assertEquals(start, die.assertIsDisplayed().getUnclippedBoundsInRoot())
        }
    }

    @Test
    fun noStyleHasTheRingBeforeTheCardIsKnown() {
        val look = CardStyle.entries.last().look
        val unknown = ForgeUiState(CardPassage("The sea was calm.", 3, "Tides", null, 9, "The quay"), BlankTiles,
            shelf = ForgeShelf(listOf(SavedStyle("a", "Deux moitiés", look.copy(style = "a")))))
        var state by mutableStateOf(unknown)

        compose.setContent { NovelRealmTheme { Column { StyleTab(state) {} } } }
        compose.onNodeWithText("Deux moitiés").assertIsNotSelected()

        compose.runOnIdle { state = unknown.copy(work = CardWork(CardDraft(CardRecipe(look)))) }
        compose.onNodeWithText("Deux moitiés").assertIsNotSelected()

        compose.runOnIdle { state = state.copy(justKept = "a") }
        compose.onNodeWithText("Deux moitiés").assertIsDisplayed().assertIsSelected()
    }
}
