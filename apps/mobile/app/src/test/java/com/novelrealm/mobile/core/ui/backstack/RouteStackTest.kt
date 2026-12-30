package com.novelrealm.mobile.core.ui.backstack

import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.ui.opening.RoutePreparation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

private data object Start : NavKey

private data class Page(val id: Long) : NavKey

private data object Search : NavKey

/** The longest a push waits for its screen, as RouteStack sets it. */
private const val BUDGET_MILLIS = 120L

class RouteStackTest {

    private val stack = RouteStack(mutableListOf(Start), EntryHandles())

    @Test
    fun backNeverLeavesAnEmptyWindow() {
        stack.push(Page(1))

        stack.pop()

        val popped = stack.pop()

        assertFalse(popped)
        assertEquals(listOf(Start), stack.routes)
    }

    @Test
    fun aRouteOpenedTwiceKeepsTwoEntriesApart() {
        stack.push(Page(1))
        stack.push(Search)
        stack.push(Page(1))

        val keys = stack.places.map { it.contentKey }

        assertEquals(keys.distinct(), keys)
    }

    @Test
    fun aMoveBackToARoutePopsTheRoutesOverIt() {
        listOf(Page(1), Search, Page(2)).forEach(stack::push)

        stack.popTo(Search::class, inclusive = true)

        assertEquals(listOf(Start, Page(1)), stack.routes)
    }

    @Test
    fun aMoveBackToAMissingRouteLeavesTheStackAsItIs() {
        stack.push(Page(1))

        stack.popTo(Search::class)

        assertEquals(listOf(Start, Page(1)), stack.routes)
    }

    @Test
    fun aSingleTopRouteTakesThePlaceOfTheOneOfItsKindOnTop() {
        stack.push(Page(1))

        stack.pushSingleTop(Page(2))
        stack.pushSingleTop(Page(2))
        stack.pushSingleTop(Search)

        assertEquals(listOf(Start, Page(2), Search), stack.routes)
    }

    @Test
    fun everyMoveSkipsAScreenClosedUnderTheOthers() {
        listOf(Page(1), Search, Page(2)).forEach(stack::push)
        stack.replaceAt(2, null)

        stack.popTo(Search::class)
        stack.pushSingleTop(Page(3))
        assertEquals(listOf(StackPlace(0, Start), StackPlace(1, Page(1)), StackPlace(3, Page(3))), stack.places)

        stack.popTo(Page::class, inclusive = true)
        assertEquals(listOf(Start, Page(1)), stack.routes)
    }

    @Test
    fun anEntryKeepsItsHandleUntilItLeavesTheStack() {
        stack.push(Page(1))
        stack.handleOf(1)["key"] = "value"

        val kept = stack.handleOf(1).get<String>("key")
        stack.entries.forget(StackPlace(1, Page(1)).contentKey)

        assertEquals("value", kept)
        assertEquals(null, stack.handleOf(1).get<String>("key"))
    }

    @Test
    fun aRouteWhoseScreenIsReadAheadOpensOnceItIsRead() = runTest {
        val read = CompletableDeferred<Any?>()
        val prepared = preparedStack(read)

        prepared.push(Page(1))
        runCurrent()

        val whileReading = prepared.routes.toList()

        read.complete(Unit)
        runCurrent()
        RoutePreparation.register(null)

        assertEquals(listOf(Start) to listOf(Start, Page(1)), whileReading to prepared.routes)
    }

    @Test
    fun twoQuickTouchesOpenTheirScreenOnceEvenWhileItIsReadAhead() = runTest {
        val read = CompletableDeferred<Any?>()
        val stack = preparedStack(read)

        stack.pushOnce(Page(1))
        stack.pushOnce(Page(1))
        read.complete(null)
        runCurrent()
        stack.pushOnce(Page(1))

        assertEquals(listOf(Start, Page(1)), stack.routes)

        stack.pushOnce(Page(2))
        runCurrent()
        RoutePreparation.register(null)

        assertEquals(listOf(Start, Page(1), Page(2)), stack.routes)
    }

    @Test
    fun aRouteWhoseScreenReadsTooLongOpensAfterTheBudgetUnlessTheMemberWentBack() = runTest {
        val prepared = preparedStack(CompletableDeferred())

        prepared.push(Page(1))
        advanceTimeBy(BUDGET_MILLIS + 1)

        val late = prepared.routes.toList()

        prepared.push(Page(2))

        val back = prepared.pop()

        advanceTimeBy(BUDGET_MILLIS + 1)
        RoutePreparation.register(null)

        assertEquals(Triple(listOf(Start, Page(1)), true, listOf(Start, Page(1))),
            Triple(late, back, prepared.routes))
    }

    private fun TestScope.preparedStack(read: Deferred<Any?>): RouteStack {
        RoutePreparation.register { route -> read.takeIf { route is Page } }

        return RouteStack(mutableListOf(Start), EntryHandles(), backgroundScope)
    }
}
