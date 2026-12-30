package com.novelrealm.mobile.feature.forge.grip

import androidx.compose.ui.geometry.Offset
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.feature.forge.edit.CardLevel
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.view.CardPiece
import org.junit.Assert.assertEquals
import org.junit.Test

class CardGripTest {
    private val from = Offset(100f, 100f)

    @Test
    fun theWordsStandOnTheMiddleWhenTheyComeNearIt() {
        val held = CardGrip.Move(CardPiece.TEXT, from, CardMoves(textX = 30, textY = 5, creditX = 7))

        assertEquals(CardMoves(0, 25, 7, 0), held.at(Offset(83f, 120f)))
        assertEquals(CardMoves(16, 5, 7, 0), held.at(Offset(86f, 100f)))
    }

    @Test
    fun theSignatureMovesAlone() {
        val held = CardGrip.Move(CardPiece.SIGNATURE, from, CardMoves(textX = 30))

        assertEquals(CardMoves(30, 0, -50, 20), held.at(Offset(50f, 120f)))
    }

    @Test
    fun thePictureFollowsTheFingerUpToItsEdges() {
        val held = CardGrip.Aim(from, CardPicture(panX = 40, zoom = 20))

        assertEquals(SceneEdit.Aim(30, 50, 20), held.at(Offset(169f, 100f)))
        assertEquals(SceneEdit.Aim(0, 100, 20), held.at(Offset(900f, -900f)))
    }

    @Test
    fun theHandleSizesTheWordsByItsDistanceToTheirCorner() {
        val held = CardGrip.Handle(Offset.Zero, Offset(300f, 400f), .8f)

        assertEquals(LookEdit.Level(CardLevel.SIZE, 1.6f), held.at(Offset(600f, 800f)))
    }

    @Test
    fun twoFingersSizeTheWordsOrThePictureThereIs() {
        val words = CardGrip.Pinch(200f, 1f, null)
        val picture = CardGrip.Pinch(200f, 1f, CardPicture(panX = 10, zoom = 20))

        assertEquals(LookEdit.Level(CardLevel.SIZE, 1.5f), words.at(300f))
        assertEquals(SceneEdit.Aim(10, null, 50), picture.at(250f))
        assertEquals(SceneEdit.Aim(10, null, 80), picture.at(900f))
        assertEquals(SceneEdit.Aim(10, null, 0), picture.at(20f))
    }

    @Test
    fun aSlideBackTakesTheWordsInTheirOrder() = assertEquals(2..5, CardGrip.Words(5, 2).range)
}
