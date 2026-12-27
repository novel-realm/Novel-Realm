package com.novelrealm.mobile.core.ui.noticequeue

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeferredCommitsTest {
    private val committed = mutableListOf<Long>()
    private var pending: List<PendingCommit<Long>> = emptyList()

    private fun TestScope.commits(): Pair<CoroutineScope, DeferredCommits<Long>> {
        val scope = CoroutineScope(coroutineContext + Job() + UnconfinedTestDispatcher(testScheduler))

        return scope to DeferredCommits(scope) { pending = it }
    }

    private fun DeferredCommits<Long>.remove(id: Long) = stage(id, "Commentaire supprimé") { committed += id }

    @Test
    fun aNoticeThatEndsWithoutAnnulerSendsTheRemoval() = runTest {
        val (_, removals) = commits()

        removals.remove(5)
        assertEquals(listOf(5L), pending.map { it.key })
        assertEquals(UiText.Resource(R.string.common_undo), pending.single().notice.actionLabel)
        assertTrue(removals.resolve(pending.single().notice.id, undo = false))

        assertEquals(listOf(5L), committed)
        assertEquals(emptyList<PendingCommit<Long>>(), pending)
    }

    @Test
    fun annulerTakesTheRemovalBackAndSendsNothing() = runTest {
        val (scope, removals) = commits()

        removals.remove(5)
        removals.resolve(pending.single().notice.id, undo = true)
        scope.cancel()

        assertEquals(emptyList<Long>(), committed)
        assertEquals(emptyList<PendingCommit<Long>>(), pending)
        assertFalse(removals.resolve("unknown", undo = false))
    }

    @Test
    fun closingTheScreenBeforeTheUndoResumesStillRestoresTheItem() = runTest {
        val scope = CoroutineScope(coroutineContext + Job())
        val removals = DeferredCommits<Long>(scope) { pending = it }
        val restored = mutableListOf<Long>()
        removals.stage(5, UiText.Raw("Message supprimé"), restore = { restored += 5L }) { committed += 5L }

        assertTrue(removals.resolve(pending.single().notice.id, undo = true))
        scope.cancel()
        runCurrent()

        assertTrue(committed.isEmpty())
        assertEquals(listOf(5L), restored)
        assertTrue(pending.isEmpty())
    }

    @Test
    fun aRemovalOnItsWayStaysHiddenButNoLongerOffersAnnuler() = runTest {
        val (_, removals) = commits()
        val answer = CompletableDeferred<Unit>()
        removals.stage(5, "Commentaire supprimé") { answer.await() }

        val notice = pending.single().notice.id
        removals.resolve(notice, undo = false)

        assertEquals(listOf(5L), pending.map { it.key })
        assertEquals(emptyList<NrNotice>(), pending.notices())
        assertFalse(removals.resolve(notice, undo = true))
        assertEquals(listOf(5L), pending.map { it.key })

        answer.complete(Unit)

        assertEquals(emptyList<PendingCommit<Long>>(), pending)
    }

    @Test
    fun leavingTheScreenSendsEveryRemovalStillWaiting() = runTest {
        val (scope, removals) = commits()

        removals.remove(5)
        removals.remove(6)
        scope.cancel()

        assertEquals(listOf(5L, 6L), committed)
    }

    @Test
    fun annulerGivesBackWhatTheRemovalHadTakenAwayAndTheEndOfTheNoticeDoesNot() = runTest {
        val (_, removals) = commits()
        val restored = mutableListOf<Long>()

        for ((id, undo) in listOf(5L to true, 6L to false)) {
            removals.stage(id, UiText.Raw("Message supprimé"), restore = { restored += id }) { committed += id }
            removals.resolve(pending.single().notice.id, undo)
        }

        assertEquals(listOf(5L), restored)
        assertEquals(listOf(6L), committed)
    }

    @Test
    fun aSecondRemovalOfAKeyStillWaitingIsSentOnce() = runTest {
        val (_, removals) = commits()

        removals.remove(5)

        val first = pending.single().notice.id
        removals.remove(5)
        removals.resolve(first, undo = false)

        assertEquals(listOf(5L), committed)
        assertEquals(emptyList<PendingCommit<Long>>(), pending)
    }
}
