package com.novelrealm.mobile.feature.forge.keep

import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DraftKeeperTest {
    private val written = mutableListOf<CardDraft>()
    private var full = false

    private val write: suspend (CardDraft) -> Boolean = { draft -> (!full).also { if (it) written += draft } }

    @Test
    fun keystrokesDuringAWriteKeepOnlyTheLatestDraft() = runTest {
        val keeper = DraftKeeper(this) {
            delay(800)
            write(it)
        }

        keeper.changed(draft(0))
        runCurrent()
        keeper.changed(draft(1))
        advanceTimeBy(300)
        keeper.changed(draft(2))
        advanceTimeBy(300)
        assertTrue(written.isEmpty())

        advanceUntilIdle()
        assertEquals(listOf(draft(0), draft(2)), written)
    }

    @Test
    fun aFailedWriteDoesNotBlockANewerEdit() = runTest {
        val keeper = DraftKeeper(this) {
            delay(100)
            it != draft(1) && write(it)
        }

        keeper.changed(draft(1))
        runCurrent()
        keeper.changed(draft(2))
        advanceUntilIdle()

        assertEquals(listOf(draft(2)), written)
    }

    @Test
    fun aSignatureNoteSurvivesAnInterruptionJustAfterPressingDone() = runTest {
        val keeper = DraftKeeper(this, write)
        val card = draft(1)
        val note = card.copy(recipe = card.recipe.copy(credits = card.recipe.credits.copy(note = "Winter garden")))

        keeper.changed(note)
        advanceTimeBy(200)

        assertEquals(listOf(note), written)
    }

    @Test
    fun aFinishedGestureReachesDiskBeforeTheNextPause() = runTest {
        val keeper = DraftKeeper(this, write)

        keeper.changed(draft(1))
        runCurrent()

        assertEquals(listOf(draft(1)), written)
    }

    @Test
    fun aDraftThatCouldNotBeWrittenGoesWithTheNextFlush() = runTest {
        val keeper = DraftKeeper(this, write)
        full = true

        keeper.changed(draft(1))
        advanceUntilIdle()
        assertFalse(keeper.flush())

        full = false
        assertTrue(keeper.flush())

        assertEquals(listOf(draft(1)), written)
    }

    @Test
    fun aProcessKilledDuringRenderingLeavesTheLastEditOnDisk() = runTest {
        val keeper = DraftKeeper(this, write)
        keeper.changed(draft(1))
        advanceUntilIdle()
        keeper.changed(draft(2))

        keeper.replacing({
            assertEquals(draft(2), written.last())
            false
        }) { it }

        assertEquals(listOf(draft(1), draft(2)), written)
    }

    @Test
    fun aSavedCardLeavesNoDraftBehind() = runTest {
        val keeper = DraftKeeper(this, write)

        keeper.changed(draft(1))
        keeper.replacing({
            assertEquals(listOf(draft(1)), written)
            written.clear()

            true
        }) { it }

        advanceUntilIdle()

        assertTrue(written.isEmpty())
    }

    @Test
    fun aSaveThatFailedLeavesTheDraftToWrite() = runTest {
        val keeper = DraftKeeper(this, write)

        keeper.changed(draft(1))
        keeper.replacing({ false }) { it }
        keeper.flush()

        assertEquals(listOf(draft(1)), written)
    }

    private fun draft(step: Int) = CardDraft(CardRecipe(CardLook(blur = step)))
}
