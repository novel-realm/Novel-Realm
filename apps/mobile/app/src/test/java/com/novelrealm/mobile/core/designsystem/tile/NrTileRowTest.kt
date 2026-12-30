package com.novelrealm.mobile.core.designsystem.tile

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Enough to lay the row again, and half of what a scroll to the same tile takes. */
private const val FRAMES = 4

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NrTileRowTest {
    @get:Rule val compose = createComposeRule()

    private var chosen by mutableStateOf("Ink")
    private val drawn = mutableListOf<String>()
    private val held = mutableListOf<String>()

    private fun show(disabled: String? = null, names: List<String> = listOf("Ink", "Sky", "Relic")) {
        compose.setContent {
            NovelRealmTheme {
                NrTileRow(NrTileRowSpec(names, { it }, chosen = names.indexOf(chosen))) { name, place ->
                    NrTile(NrTileSpec(name, NrTileSize.choice, name == chosen, enabled = name != disabled),
                        NrTileEvents({ chosen = name }, { held += name }, "Rename"), place) {
                        Picture(name)
                    }
                }
            }
        }

        compose.waitForIdle()
    }

    @Composable
    private fun Picture(name: String) = SideEffect { drawn += name }

    @Test
    fun theTargetHasOneNameEvenWhenTheCaptionIsBelowTheScrollWindow() {
        compose.setContent {
            NovelRealmTheme {
                Column(Modifier.height(60.dp).verticalScroll(rememberScrollState())) {
                    NrTile(NrTileSpec("Sky", NrTileSize.style, true), NrTileEvents({}))
                }
            }
        }

        val tile = compose.onNode(hasClickAction() and hasText("Sky"), useUnmergedTree = true)

        tile.assertIsDisplayed().assertIsSelected()

        val names = compose.onNodeWithText("Sky").fetchSemanticsNode().config[SemanticsProperties.Text]

        assertEquals(listOf("Sky"), names.map { it.text })
    }

    @Test
    fun aTileTellsItsPlaceAmongTheOthers() {
        show()

        val place = compose.onNodeWithText("Sky").fetchSemanticsNode().config[SemanticsProperties.CollectionItemInfo]

        assertEquals(1, place.columnIndex)
    }

    @Test
    fun choosingATileMovesTheChoiceWithoutDrawingTheOtherPicturesAgain() {
        show()
        drawn.clear()
        compose.onNodeWithText("Sky").performClick().assertIsSelected()
        compose.waitForIdle()

        assertEquals("Sky", chosen)
        assertEquals(emptyList<String>(), drawn.filter { it == "Relic" })
    }

    @Test
    fun aLongPressDoesNotChoose() {
        show()
        compose.onNodeWithText("Relic").performTouchInput { longClick() }
        compose.waitForIdle()

        assertEquals(listOf("Relic") to "Ink", held to chosen)
    }

    @Test
    fun aFaintTileTakesNoTouch() {
        show(disabled = "Sky")
        compose.onNodeWithText("Sky").assertIsNotEnabled().performClick()
        compose.waitForIdle()

        assertEquals("Ink", chosen)
    }

    @Test
    fun aChoiceKnownLateIsThereAtOnceWithoutAScroll() {
        var known by mutableStateOf<Int?>(null)

        compose.setContent {
            NovelRealmTheme {
                NrTileRow(NrTileRowSpec(List(20) { "Tile $it" }, { it }, chosen = known)) { name, place ->
                    NrTile(NrTileSpec(name, NrTileSize.choice), NrTileEvents({}), place)
                }
            }
        }

        compose.onNodeWithText("Tile 0").assertIsDisplayed()

        compose.mainClock.autoAdvance = false
        known = 11
        repeat(FRAMES) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
        }

        compose.onNodeWithText("Tile 11").assertIsDisplayed()
    }

    @Test
    fun aRowOpensOnTheChosenTileAndFollowsAChoiceMadeElsewhere() {
        chosen = "Tile 11"
        show(names = List(20) { "Tile $it" })
        compose.onNodeWithText("Tile 11").assertIsDisplayed()

        chosen = "Tile 2"
        compose.waitForIdle()
        compose.onNodeWithText("Tile 2").assertIsDisplayed()
        compose.onNodeWithText("Tile 11").assertDoesNotExist()
    }
}
