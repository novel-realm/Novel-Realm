package com.novelrealm.mobile.feature.forge.ground

import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.novelrealm.mobile.core.data.card.dressing.CardLimits
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.feature.forge.edit.CardWork
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.panel.BlankTiles
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class PicturePageTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun aNovelWithoutACoverStandsOnThePaintingItWasGiven() {
        show(CardStyle.GREAT_SKY)

        compose.onNodeWithText("Tableaux").assertIsSelected()
        compose.onNodeWithText("Sans image").assertIsNotSelected()
    }

    @Test
    fun aCardOnAColourStandsOnNoPainting() {
        show(CardStyle.PAGE)

        compose.onNodeWithText("Tableaux").assertIsNotSelected()
        compose.onNodeWithText("Sans image").assertIsSelected()
    }

    private fun show(style: CardStyle) {
        val state = ForgeUiState(CardPassage("At sea", 3, "Tides", null, 9, "The quay"), BlankTiles,
            work = CardWork(CardDraft(CardRecipe(style.look))), limits = CardLimits(covered = false))

        compose.setContent { NovelRealmTheme { PicturePage(state, {}) } }
    }
}
