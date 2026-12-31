package com.novelrealm.mobile.feature.forge.edit

import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

class CardWorkTest {
    private val start = CardWork(sized(1f))

    private fun CardWork.applyEdit(edit: CardEdit, now: Long) =
        edited(draft.edited(edit, CardBase("At sea")), edit.thread, now)

    @Test
    fun restoringABareDraftKeepsTheLastPictureEffectEvenAfterHistoryFills() {
        val bare = start.edited(on(CardGround.HALF)).edited(on(CardGround.PLAIN))
        val reopened = CardWork(Json.decodeFromString<CardDraft>(Json.encodeToString(bare.draft)))
        val long = (1..60).fold(bare) { work, step ->
            work.edited(on(if (step % 2 == 0) CardGround.PLAIN else CardGround.GLOW))
        }

        assertEquals(CardGround.HALF, reopened.ground)
        assertEquals(CardGround.HALF, long.ground)
        assertEquals(CardGround.HALF, bare.edited(on(CardGround.FADE)).undone().ground)
    }

    @Test
    fun aQuickSignatureDragLeavesTheSentenceWhereItWasOnUndo() {
        val moved = CardMoves(textY = 80)
        val words = start.applyEdit(SceneEdit.Move(moved), 100)
        val signed = words.applyEdit(SceneEdit.Move(moved.copy(creditX = 60)), 999)

        assertEquals(words.draft, signed.undone().draft)
        assertEquals(signed.draft, signed.undone().redone().draft)
    }

    @Test
    fun panningAndZoomingTakeSeparateStepsEvenAtTheSameInstant() {
        val pan = start.applyEdit(SceneEdit.Aim(12, 53, 0), 100)
        val zoom = pan.applyEdit(SceneEdit.Aim(12, 53, 20), 100)

        assertEquals(pan.draft, zoom.undone().draft)
        assertEquals(start.draft, zoom.undone().undone().draft)
    }

    @Test
    fun successiveDragsAndResizesEachHaveOneStepButTypingStillGroups() {
        val words = start.applyEdit(SceneEdit.Move(CardMoves(textY = 80)), 100)
        val lower = words.applyEdit(SceneEdit.Move(CardMoves(textY = 90)), 200)
        val big = lower.applyEdit(LookEdit.Level(CardLevel.SIZE, 1.2f), 300)
        val small = big.applyEdit(LookEdit.Level(CardLevel.SIZE, .8f), 400)
        val typed = small.applyEdit(WordEdit.Note("A"), 500).applyEdit(WordEdit.Note("Al"), 600)

        assertEquals(words.draft, lower.undone().draft)
        assertEquals(big.draft, small.undone().draft)
        assertEquals(small.draft, typed.undone().draft)
    }

    @Test
    fun quickShadesInOnePickerUndoTogetherWithoutMergingDotsOrOtherTools() {
        val first = LookEdit.Tint(CardTint.LETTERS, CardColor("#AA1122"), fromPicker = true)
        val second = first.copy(color = CardColor("#AA7733"))
        val quick = start.applyEdit(first, 100).applyEdit(second, 999)
        val later = quick.applyEdit(first, 1899)
        val dot = later.applyEdit(second.copy(fromPicker = false), 1900)
        val frame = quick.applyEdit(first.copy(target = CardTint.FRAME), 1000)

        assertEquals(start.draft, quick.undone().draft)
        assertEquals(quick.draft, quick.undone().redone().draft)
        assertEquals(quick.draft, later.undone().draft)
        assertEquals(later.draft, dot.undone().draft)
        assertEquals(quick.draft, frame.undone().draft)
    }

    @Test
    fun aChangeCanBeUndoneThenRedone() {
        val changed = start.edited(sized(1.2f))

        assertFalse(start.canUndo)
        assertEquals(start.draft, changed.undone().draft)
        assertEquals(changed.draft, changed.undone().redone().draft)
        assertFalse(changed.undone().canUndo)
        assertFalse(changed.undone().redone().canRedo)
    }

    @Test
    fun aChangeAfterAnUndoForgetsWhatWasUndone() {
        val other = start.edited(sized(1.2f)).undone().edited(sized(.8f))

        assertFalse(other.canRedo)
        assertEquals(start.draft, other.undone().draft)
    }

    @Test
    fun fiftyStepsAreKept() {
        val work = (1..60).fold(start) { work, step -> work.edited(sized(step / 100f)) }
        val back = generateSequence(work) { it.undone().takeIf { _ -> it.canUndo } }.toList()

        assertEquals(51, back.size)
        assertEquals(sized(.1f), back.last().draft)
    }

    @Test
    fun editsOfOneThreadThatFollowEachOtherAreOneStep() {
        val typed = start.edited(sized(1.1f), "note", 1_000).edited(sized(1.2f), "note", 1_800)
        val rested = typed.edited(sized(1.3f), "note", 2_701)

        assertEquals(start.draft, typed.undone().draft)
        assertEquals(sized(1.2f), rested.undone().draft)
        assertEquals(sized(1.2f), typed.edited(sized(1.3f), "size", 1_900).undone().draft)
    }

    @Test
    fun movingTheClockBackDoesNotMergeTwoSizeChanges() {
        val first = start.edited(sized(.74f), "size", 3_601_000)
        val second = first.edited(sized(1.29f), "size", 3_000)

        assertEquals(first.draft, second.undone().draft)
        assertEquals(second.draft, second.undone().redone().draft)
    }

    @Test
    fun nothingChangedIsNoStep() = assertSame(start, start.edited(start.draft, "size", 5))

    @Test
    fun theLastGroundWithAPictureIsRemembered() {
        val half = start.edited(on(CardGround.HALF))

        assertEquals(CardGround.HALF, half.edited(on(CardGround.PLAIN)).edited(on(CardGround.GLOW)).ground)
        assertEquals(CardGround.COVER, CardWork(on(CardGround.PLAIN)).ground)
    }

    private fun sized(size: Float) = CardDraft(CardRecipe(CardLook(style = "ciel", size = size)))

    private fun on(ground: CardGround) = CardDraft(CardRecipe(CardLook(ground = ground)))
}
