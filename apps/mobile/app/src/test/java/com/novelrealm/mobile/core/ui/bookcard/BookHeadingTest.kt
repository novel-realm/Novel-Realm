package com.novelrealm.mobile.core.ui.bookcard

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.favorite.BookLibraryAction
import com.novelrealm.mobile.core.ui.novel.veiledChapterLine
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class BookHeadingTest {
    @get:Rule val compose = createComposeRule()

    private val context get() = RuntimeEnvironment.getApplication()
    private val novel = HeadingBook("Dracula", null, "Bram Stoker")

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "fr-w320dp")
    fun doublingTextOnANarrowPostKeepsTheWordLibraryTogether() {
        val placement = BookPlacement.Post(BookLibraryAction.Add {})

        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                NovelRealmTheme { BookHeading(novel, placement, Modifier.width(288.dp)) }
            }
        }

        val label = context.getString(R.string.history_add_to_library_description)
        val button = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        button.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)

        val layout = layouts.single()
        assertEquals(layout.getLineForOffset(label.lastIndexOf(' ') + 1), layout.getLineForOffset(label.lastIndex))
    }

    @Test
    fun aPostShowsTheAuthorAndTheAddActionTurnsIntoANonClickableLabel() {
        val added = mutableStateOf(false)

        compose.setContent {
            NovelRealmTheme {
                val action = if (added.value) BookLibraryAction.InLibrary
                    else BookLibraryAction.Add { added.value = true }

                BookHeading(novel, BookPlacement.Post(action))
            }
        }

        compose.onNodeWithText("Bram Stoker").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.history_add_to_library_description)).performClick()
        compose.onNodeWithText(context.getString(R.string.novel_in_library_label)).assertHasNoClickAction()
    }

    @Test
    fun aChapterReplacesTheAuthorAndTheLibraryAction() {
        val book = novel.copy(chapter = veiledChapterLine(118))

        compose.setContent {
            NovelRealmTheme { BookHeading(book, BookPlacement.Message(BookLibraryAction.InLibrary)) }
        }

        compose.onNodeWithText(context.getString(R.string.common_chapter_number, "118")).assertIsDisplayed()
        compose.onNodeWithText("Bram Stoker").assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.novel_in_library_label)).assertDoesNotExist()
    }

    @Test
    fun atDoubleTextSizeTheMessageStillOffersTheShortAction() {
        val added = mutableListOf<String>()

        compose.setContent {
            val density = Density(LocalDensity.current.density, fontScale = 2f)

            CompositionLocalProvider(LocalDensity provides density) {
                NovelRealmTheme(darkTheme = true) {
                    BookHeading(novel, BookPlacement.Message(BookLibraryAction.Add { added += novel.title }))
                }
            }
        }

        compose.onNodeWithText(context.getString(R.string.novel_add_to_library_label))
            .assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("Dracula"), added) }
    }

    @Test
    fun choosingAChapterAndRemovingTheBookHaveSeparateTargets() {
        val events = mutableListOf<String>()
        val placement = BookPlacement.Composer({ events += "remove" }, { events += "choose" })

        compose.setContent { NovelRealmTheme { BookHeading(novel, placement) } }

        compose.onNodeWithText(context.getString(R.string.ui_chapter_whole_novel_label))
            .assertHeightIsAtLeast(NrSize.touch).performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.feed_remove_novel_description))
            .assertHeightIsAtLeast(NrSize.touch).assertWidthIsAtLeast(NrSize.touch).performClick()
        compose.runOnIdle { assertEquals(listOf("choose", "remove"), events) }
    }
}
