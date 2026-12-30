package com.novelrealm.mobile.core.ui.attachment.line

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.bookcard.HeadingBook
import com.novelrealm.mobile.core.ui.card.picture.CardFace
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
class AttachmentLineTest {
    @get:Rule val compose = createComposeRule()

    private val context get() = RuntimeEnvironment.getApplication()

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aMessageAttachmentStandsOutFromTheConversationBeforeSending() {
        var surface = Color.Unspecified

        compose.setContent {
            NovelRealmTheme(darkTheme = true) {
                surface = MaterialTheme.colorScheme.surfaceContainerHigh
                AttachmentLine(Attachment.Book(HeadingBook("Dracula", null)), AttachmentPlace.Message, {})
            }
        }

        val pixels = compose.onRoot().captureToImage().toPixelMap()

        assertEquals(surface, pixels[pixels.width / 2, 2])
    }

    @Test
    fun choosingTheChapterInAMessageDoesNotRemoveTheAttachment() {
        val events = mutableListOf<String>()
        val book = Attachment.Book(HeadingBook("Dracula", null)) { events += "choose" }

        compose.setContent {
            NovelRealmTheme { AttachmentLine(book, AttachmentPlace.Message, { events += "remove" }) }
        }

        compose.onNodeWithText("Dracula").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.ui_chapter_whole_novel_label)).performClick()
        compose.runOnIdle { assertEquals(listOf("choose"), events) }

        compose.onNodeWithContentDescription(context.getString(R.string.feed_remove_novel_description)).performClick()
        compose.runOnIdle { assertEquals(listOf("choose", "remove"), events) }
    }

    @Test
    fun aQuoteStillNamesTheChapterAndCanBeRemoved() {
        val removed = mutableListOf<Attachment>()
        val quote = Attachment.Quote(CardFace("Verse one", "Dracula", 2.0, cover = null, image = null))

        compose.setContent {
            NovelRealmTheme { AttachmentLine(quote, AttachmentPlace.Bubble, { removed += quote }) }
        }

        compose.onNodeWithContentDescription(quote.card.words).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.common_chapter_number, "2")).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.feed_remove_card_description)).performClick()
        compose.runOnIdle { assertEquals(listOf(quote), removed) }
    }

    @Test
    fun theQuoteInAMessageDraftSaysItsSentenceOnceAlongsideTheTitle() {
        val quote = Attachment.Quote(CardFace("Verse two", "Dracula", 3.0, cover = null, image = null))

        compose.setContent {
            NovelRealmTheme { AttachmentLine(quote, AttachmentPlace.Message, {}) }
        }

        compose.onNodeWithContentDescription(quote.card.words).assertIsDisplayed()
        compose.onNodeWithText(quote.card.novel)
            .assertTextEquals(quote.card.novel, context.getString(R.string.common_chapter_number, "3"))
    }

    @Test
    fun eachPhotoNamesItsOwnRemovalAndRemovesOnlyThatIndex() {
        val photos = listOf(PhotoAttachment("/a", "The sea"), PhotoAttachment("/b", "The forest"))
        val removed = mutableListOf<Int>()

        compose.setContent { NovelRealmTheme { AttachmentLine(photos, { removed += it }) } }

        compose.onNodeWithContentDescription("The forest").assertIsDisplayed()

        val remove = context.getString(R.string.feed_remove_image_description, 2)
        val tile = compose.onNodeWithContentDescription("The forest").fetchSemanticsNode().boundsInRoot
        val glyph = compose.onNodeWithContentDescription(remove, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val inset = with(compose.density) { 15.dp.toPx() }

        assertEquals(inset, tile.right - glyph.center.x, 1f)
        assertEquals(inset, glyph.center.y - tile.top, 1f)
        compose.onNodeWithContentDescription(remove)
            .assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp).performClick()
        compose.runOnIdle { assertEquals(listOf(1), removed) }
    }
}
