package com.novelrealm.mobile.feature.forge.press

import androidx.compose.ui.graphics.ImageBitmap
import com.novelrealm.mobile.core.carddraw.press.CardPart
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.feature.forge.stage.pressedCard
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StagePressTest {
    @Test
    fun draggingAStoryUsesPreviewLayersAndKeepsTheOriginalIntact() {
        val story = pressedCard("The tide turned.", CardRecipe(ratio = CardRatio.STORY))
            .copy(image = ImageBitmap(1080, 1920))

        val lifted = story.lift(CardPart.WORDS)

        assertEquals(540, lifted.part.width)
        assertEquals(960, lifted.part.height)
        assertEquals(540, lifted.rest.width)
        assertEquals(960, lifted.rest.height)
        assertEquals(1080, story.image.width)
    }
}
