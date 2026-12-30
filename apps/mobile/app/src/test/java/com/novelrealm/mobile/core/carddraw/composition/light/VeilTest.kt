package com.novelrealm.mobile.core.carddraw.composition.light

import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.carddraw.press.CardPart
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.CardSheet
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.designsystem.tonal.luminanceOf
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val CLOUD = 0xFFD8D4CC.toInt()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VeilTest {
    @Test
    fun darkeningABrightPictureDarkensItAndTurnsItsLettersLight() {
        val bright = card(CardLook(ground = CardGround.COVER, dim = 0))
        val dark = card(CardLook(ground = CardGround.COVER, dim = 80))

        assertTrue(luminanceOf(bright.colors.ink) < MIDDLE)
        assertTrue(luminanceOf(dark.colors.ink) > MIDDLE)
        assertTrue(dark.light() < bright.light() / 2)
    }

    @Test
    fun darkeningNeverWhitensThePictureUnderLettersChosenDark() {
        val look = CardLook(ground = CardGround.COVER, ink = CardColor.NIGHT)

        assertTrue(card(look.copy(dim = 50)).light() < card(look.copy(dim = 0)).light())
    }

    private fun card(look: CardLook): CardSheet {
        val palette = CardPalette(
            Color.BLUE, Color.CYAN, Color.BLACK, Color.GRAY, Color.WHITE, Color.WHITE, Color.BLACK,
        )

        val picture = createBitmap(200, 250).apply { eraseColor(CLOUD) }
        val pictures = CardPictures(picture, palette, ForgeFonts(RuntimeEnvironment.getApplication().assets))

        return CardPress.compose(CardRecipe(look), CardSubject("A short line.", "Novel", "Chapter 2"), pictures)
    }

    private fun CardSheet.light(): Double {
        val drawn = createBitmap(108, 135)

        draw(Canvas(drawn), CardPart.GROUND)

        return luminanceOf(drawn[54, 67])
    }

    private companion object {
        const val MIDDLE = .4
    }
}
