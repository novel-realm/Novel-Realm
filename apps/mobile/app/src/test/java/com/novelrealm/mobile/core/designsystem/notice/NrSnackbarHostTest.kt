package com.novelrealm.mobile.core.designsystem.notice

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NrSnackbarHostTest {
    @get:Rule val compose = createComposeRule()

    private val first = NrNotice("first", "Removed", "Undo")
    private val second = first.copy(id = "second")
    private val bar = SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)

    private val removal = first.copy(id = "removal", endsWithScreen = true)
    private val waiting = removal.copy(id = "waiting")
    private val status = NrNotice("status", "Saved")
    private val results = mutableListOf<Pair<String, NrNoticeResult>>()
    private val shown = mutableStateOf(true)
    private val layer = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }

    // A snackbar still up when a test ends leaves the shared frame clock of Compose waiting in the tests that follow.
    @After
    fun leaveTheScreen() {
        compose.runOnIdle { shown.value = false }
        compose.waitForIdle()
    }

    @Test
    fun aPromptWithAnExplicitDismissButtonWaitsForTheReadersChoice() {
        val prompt = first.copy(withDismissAction = true, indefinite = true)
        val queue = NrNoticeQueue(listOf(prompt)) { id, result -> results += id to result }

        compose.setContent { NovelRealmTheme { NrSnackbarHost(queue) } }
        compose.mainClock.advanceTimeBy(30_000L)
        compose.onNodeWithText("Undo").performClick()
        compose.onNode(bar).assertDoesNotExist()

        assertEquals(listOf("first" to NrNoticeResult.Performed), results)
    }

    @Test
    fun anExplicitUndoWindowEndsAfterFiveSeconds() {
        val timed = removal.copy(timeoutMillis = 5_000L)
        val queue = NrNoticeQueue(listOf(timed)) { id, result -> results += id to result }

        compose.setContent { NovelRealmTheme { NrSnackbarHost(queue) } }
        compose.mainClock.advanceTimeBy(4_500L)
        compose.onNodeWithText("Undo").assertExists()

        compose.mainClock.advanceTimeBy(750L)
        compose.onNode(bar).assertDoesNotExist()

        assertEquals(listOf("removal" to NrNoticeResult.Dismissed), results)
    }

    @Test
    fun twoMatchingNoticesDeliverTheirOwnActionOrDismissalExactlyOnce() {
        val queue = NrNoticeQueue(listOf(first, second)) { id, result -> results += id to result }

        compose.setContent { NovelRealmTheme { NrSnackbarHost(queue) } }
        compose.onNodeWithText("Undo").performClick()
        compose.onNode(bar).performSemanticsAction(SemanticsActions.Dismiss)
        compose.onNode(bar).assertDoesNotExist()

        assertEquals(listOf("first" to NrNoticeResult.Performed, "second" to NrNoticeResult.Dismissed), results)
    }

    @Test
    fun aWithdrawnNoticeCannotAffectTheNextOne() {
        val pending = mutableStateOf(listOf(first))

        compose.setContent {
            val queue = NrNoticeQueue(pending.value) { id, result -> results += id to result }

            NovelRealmTheme { NrSnackbarHost(queue) }
        }

        compose.onNodeWithText("Undo").assertExists()
        compose.runOnIdle { pending.value = listOf(second) }
        compose.onNode(bar).performTouchInput { swipeLeft() }
        compose.onNode(bar).assertDoesNotExist()

        assertEquals(listOf("second" to NrNoticeResult.Dismissed), results)
    }

    @Test
    fun leavingTheScreenEndsTheNoticesThatEndWithItAndNoOther() {
        show()

        leaveTheScreen()

        assertEquals(listOf("removal" to NrNoticeResult.Dismissed, "waiting" to NrNoticeResult.Dismissed), results)
    }

    @Test
    fun aRotationEndsNothing() {
        val rotating = object : Activity() {
            override fun isChangingConfigurations() = true
        }

        show(rotating)
        moveTo(Lifecycle.State.CREATED)
        leaveTheScreen()

        assertEquals(emptyList<Pair<String, NrNoticeResult>>(), results)
    }

    @Test
    fun aScreenThatStopsOnceWhileItOpensKeepsItsNoticesUntilItIsLeft() {
        show(opened = Lifecycle.State.STARTED)
        moveTo(Lifecycle.State.CREATED)
        moveTo(Lifecycle.State.RESUMED)

        assertEquals(emptyList<Pair<String, NrNoticeResult>>(), results)

        moveTo(Lifecycle.State.CREATED)

        assertEquals(listOf("removal", "waiting"), results.map { it.first })
    }

    private fun moveTo(state: Lifecycle.State) = compose.runOnIdle { layer.lifecycle.currentState = state }

    private fun show(activity: Activity? = null, opened: Lifecycle.State = Lifecycle.State.RESUMED) {
        val queue = NrNoticeQueue(listOf(removal, status, waiting)) { id, result -> results += id to result }

        moveTo(opened)
        compose.setContent {
            CompositionLocalProvider(LocalActivity provides activity, LocalLifecycleOwner provides layer) {
                NovelRealmTheme { if (shown.value) NrSnackbarHost(queue) }
            }
        }

        compose.onNodeWithText("Removed").assertExists()
    }
}
