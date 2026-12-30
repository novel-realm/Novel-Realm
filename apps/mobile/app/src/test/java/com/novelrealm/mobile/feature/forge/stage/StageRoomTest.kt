package com.novelrealm.mobile.feature.forge.stage

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.ui.card.alone.AloneRoom
import org.junit.Assert.assertEquals
import org.junit.Test

class StageRoomTest {
    private val room = StageRoom(Rect(18f, 110f, 394f, 580f), AloneRoom(Size(412f, 915f), 50f, 800f, 8f))

    @Test
    fun theCardFillsTheRoomOverTheToolsInItsOwnShape() {
        assertEquals(Rect(18f, 110f, 394f, 580f), room.card(CardRatio.PORTRAIT, byItself = false))
        assertEquals(376f, room.card(CardRatio.SQUARE, byItself = false).height, .01f)
        assertEquals(470f * 9 / 16, room.card(CardRatio.STORY, byItself = false).width, .01f)
    }

    @Test
    fun aPointOfTheScreenIsReadOnTheCardAndBack() {
        val card = Rect(100f, 200f, 640f, 875f)

        assertEquals(Offset(540f, 100f), card.unitsOf(Offset(370f, 250f)))
        assertEquals(Rect(110f, 220f, 150f, 260f), card.onScreen(CardBox(20f, 40f, 100f, 120f)))
    }
}
