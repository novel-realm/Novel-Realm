package com.novelrealm.mobile.feature.forge.panel

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import com.novelrealm.mobile.core.carddraw.press.CardColors
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.feature.forge.edit.CardTint
import com.novelrealm.mobile.feature.forge.edit.CardWork
import com.novelrealm.mobile.feature.forge.editor.ForgeStage
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.stage.pressedCard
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
class TintRowTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun thePickerStartsOnTheColourTheChosenPenDraws() {
        val colors = CardColors(1, 2, 3, mark = 4, line = 5, frame = 6)

        assertEquals(colors.mark, CardTint.MARK.seen(colors, CardPen.MARKER))

        for (pen in listOf(CardPen.PEN, CardPen.CIRCLE, CardPen.BRUSH, CardPen.COLOR)) {
            assertEquals(colors.line, CardTint.MARK.seen(colors, pen))
            assertEquals(colors.ink, CardTint.LETTERS.seen(colors, pen))
        }
    }

    @Test
    fun aCardOnItsPictureOffersTheColoursOfThatPicture() {
        show(CardStyle.GREAT_SKY)

        assertEquals(OfThePicture, secondColour())
    }

    @Test
    fun aCardWithoutAPictureOffersTheColoursItIsPaintedWith() {
        show(CardStyle.PAGE)

        assertEquals(OfTheNovel, secondColour())
    }

    private fun show(style: CardStyle) {
        val recipe = CardRecipe(style.look)
        val card = pressedCard("At sea", recipe).let {
            val gray = it.pictures.palette

            it.copy(pictures = it.pictures.copy(palette = gray.copy(second = OfThePicture.toArgb()),
                novel = gray.copy(second = OfTheNovel.toArgb())))
        }

        val state = ForgeUiState(CardPassage("At sea", 3, "Tides", null, 9, "The quay"), BlankTiles,
            work = CardWork(CardDraft(recipe)), stage = ForgeStage(card))

        compose.setContent { NovelRealmTheme { TintRow(CardTint.MARK, state, {}) } }
    }

    private fun secondColour(): Color {
        val dot = compose.onNodeWithContentDescription("Deuxième couleur du roman").captureToImage().toPixelMap()

        return dot[dot.width / 2, dot.height / 2]
    }

    private companion object {
        val OfThePicture = Color(0xFFC6721F)
        val OfTheNovel = Color(0xFFC83C1E)
    }
}
