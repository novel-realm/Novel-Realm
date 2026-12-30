package com.novelrealm.mobile.feature.forge.grip

import androidx.compose.ui.geometry.Offset
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.feature.forge.stage.pressedCard
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CardReachTest {
    @Test
    fun aRightToLeftSelectionKeepsReadingOrderAndTheWordsStayInPlace() {
        val passage = "فتح الباب"
        val sheet = pressedCard(passage, mode = CardMode.PHRASE).sheet

        assertEquals(CardRange(0, passage.length), sheet.rangeOf(0..1))
        assertEquals(listOf("فتح", "الباب"), sheet.words.map { it.text })
        assertTrue(sheet.words.first().box.left > sheet.words.last().box.left)
    }

    @Test
    fun shorteningTheQuoteLeavesOnlyRealWordsAvailableToMark() {
        val kept = CardRange(4, 8)
        val recipe = CardRecipe(words = CardText(kept = kept))
        val sheet = pressedCard("The book is open", recipe).sheet

        assertEquals(listOf("book"), sheet.words.map { it.text })
        assertEquals(kept, sheet.rangeOf(0..0))
    }

    @Test
    fun aFingerAnywhereOnTheInitialTakesTheFirstWord() {
        val recipe = CardRecipe(CardLook(decor = CardDecor.DROP_CAP))
        val sheet = pressedCard("Come, little shadow. The night is young, and we have so many left.", recipe).sheet
        val first = sheet.words.first().box
        val lower = sheet.words.indexOfFirst { it.box.top > first.bottom }
        val third = sheet.words[lower].box

        assertEquals(0, sheet.wordAt(Offset(first.left - 20f, first.bottom - 5f)))
        assertEquals(0, sheet.wordAt(Offset(third.left - 20f, third.top + 20f)))
        assertEquals(lower, sheet.wordAt(Offset(third.left + 5f, third.top + 30f)))
    }
}
