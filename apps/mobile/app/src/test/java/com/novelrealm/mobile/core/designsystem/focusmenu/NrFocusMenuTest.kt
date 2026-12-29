package com.novelrealm.mobile.core.designsystem.focusmenu

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuRow
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class NrFocusMenuTest {
    @get:Rule val compose = createComposeRule()

    private var expanded by mutableStateOf(false)
    private var shown = Rect.Zero

    /** Lifts an item [height] tall over one action, and gives what the window shows of it. */
    private fun lift(height: Dp): Rect {
        compose.setContent {
            NovelRealmTheme {
                NrFocusMenu(NrFocusMenuSpec(expanded, listOf(NrMenuItemSpec("Copy", {}))), {}) {
                    Box(Modifier.fillMaxWidth().requiredHeight(height)
                        .onGloballyPositioned { shown = it.boundsInWindow() })
                }
            }
        }

        compose.runOnIdle { expanded = true }
        compose.waitForIdle()
        // No window tells here that it is drawn: the item rises once it has waited enough.
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()

        return shown
    }

    @Test
    fun theItemHidesAndItsCopyRisesOnlyOnceTheCopyIsDrawnOverIt() {
        val lift = FocusLift(raised = false)

        compose.setContent {
            val haptics = rememberNrHaptics()

            LaunchedEffect(expanded) { if (expanded) lift.raise(NrMotion.Full, haptics) else lift.lower(NrMotion.Full) }
        }

        compose.runOnIdle { expanded = true }
        compose.runOnIdle {
            assertTrue(lift.shown)
            assertFalse(lift.covered)
            assertEquals(0f, lift.progress.value)
            lift.cover()
            assertTrue(lift.covered)
        }

        compose.runOnIdle {
            assertEquals(1f, lift.progress.value)
            assertEquals(1f, lift.travel.value)
            expanded = false
        }

        compose.runOnIdle { assertFalse(lift.covered) }
    }

    @Test
    fun theCopyAndTheActionsShareTheSpaceLeftByTheReactions() {
        assertEquals(188, focusRoom(safeHeight = 460, other = 184, accessory = 64, gap = 8))
        assertEquals(252, focusRoom(safeHeight = 460, other = 184, accessory = 0, gap = 8))
        assertEquals(0, focusRoom(safeHeight = 100, other = 40, accessory = 64, gap = 8))
    }

    @Test
    fun theGroupMovesOnlyEnoughToKeepBothEndsBetweenTheSystemBars() {
        assertEquals(0, fitShift(start = 80, end = 300, min = 30, max = 420))
        assertEquals(12, fitShift(start = 18, end = 300, min = 30, max = 420))
        assertEquals(-44, fitShift(start = 80, end = 464, min = 30, max = 420))
    }

    @Test
    fun keyboardNavigationSkipsTheBackdropAndTheLiftedCopy() {
        lateinit var modes: InputModeManager
        compose.setContent {
            NovelRealmTheme {
                val spec = NrFocusMenuSpec(true, listOf(NrMenuItemSpec("Reply", {})), accessory = {
                    modes = LocalInputModeManager.current
                    NrMenuRow(NrMenuItemSpec("React", {}), {})
                })

                NrFocusMenu(spec, {}) {
                    Box(Modifier.fillMaxWidth().requiredHeight(48.dp).focusable()) {
                        Box(Modifier.matchParentSize().focusable())
                    }
                }
            }
        }

        compose.runOnIdle { modes.requestInputMode(InputMode.Keyboard) }
        compose.onNodeWithText("React").assertIsFocused().performKeyInput { pressKey(Key.Tab) }
        compose.onNodeWithText("Reply").assertIsFocused().performKeyInput { pressKey(Key.DirectionUp) }
        compose.onNodeWithText("React").assertIsFocused()
    }

    @Test
    fun withoutQuickReactionsFocusGoesToTheFirstMenuAction() {
        lateinit var modes: InputModeManager
        compose.setContent {
            NovelRealmTheme {
                NrFocusMenu(NrFocusMenuSpec(true, listOf(NrMenuItemSpec("Copy", {}))), {}) {
                    modes = LocalInputModeManager.current
                    Box(Modifier.fillMaxWidth().requiredHeight(48.dp).focusable())
                }
            }
        }

        compose.runOnIdle { modes.requestInputMode(InputMode.Keyboard) }
        compose.onNodeWithText("Copy").assertIsFocused()
    }

    @Test
    fun aTallItemLiftsWholeWhenItsActionsLeaveItTheRoom() {
        val height = 500.dp
        val lifted = lift(height)

        assertTrue("The window shows $lifted", lifted.height >= with(compose.density) { height.toPx() })
    }

    @Test
    fun anItemTallerThanTheWindowLeavesItsActionsTheirRoom() {
        val lifted = lift(2000.dp)
        val action = compose.onNodeWithText("Copy").fetchSemanticsNode().boundsInWindow

        assertTrue("The copy ends at ${lifted.bottom}, the action starts at ${action.top}",
            lifted.bottom <= action.top && action.height >= with(compose.density) { 48.dp.toPx() })
    }
}
