package com.novelrealm.mobile.feature.socialfeed.menu

import android.content.ClipboardManager
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.mobile.core.designsystem.sheetmotion.rememberSheetExit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import com.novelrealm.client.model.PostMediaResponse
import com.novelrealm.client.model.QuotePrintResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.image.cardFields
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.publication.gifPost
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class PostMenuTest {
    @get:Rule val screen = ScreenshotRule()

    @Test
    fun aGifWithACompatibilityStillSharesAsTextWithItsLink() {
        assertFalse(gifPost().downloadable)
    }

    @Test
    fun onlyALivePostByTheMemberOffersEditing() {
        val compose = screen.compose
        val own = socialPost(7, text = "The ending").copy(mine = true)
        val post = mutableStateOf(own)
        var edits = 0
        val events = PostMenuEvents({}, {}, {}, {}, {}, { edits++ })
        val edit = compose.activity.getString(R.string.common_edit)

        screen.show { PostMenuSheet(post.value, null, events, rememberSheetExit {}) }

        compose.onNodeWithText(edit).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.feed_copy_text_label)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.common_delete)).assertIsDisplayed()

        compose.runOnIdle { post.value = own.copy(takenDown = true) }
        compose.onNodeWithText(edit).assertDoesNotExist()

        compose.runOnIdle { post.value = own.copy(mine = false) }
        compose.onNodeWithText(edit).assertDoesNotExist()
        assertEquals(1, edits)
    }

    @Test
    fun copyingTheAuthorsCaptionKeepsItAheadOfTheAttachedQuote() {
        val quote = socialPost(7, kind = SocialPostKind.QUOTE, text = "At sea")
        val post = quote.copy(mine = true, content = quote.content?.copy(quotedText = "The tide came in."))

        assertEquals("At sea", copiedText(post))
    }

    @Test
    fun copyingAnotherReadersCardWithoutACaptionCopiesThePrint() {
        val quote = socialPost(7, kind = SocialPostKind.QUOTE, text = "Caption")
        val words = CardText(CardRange(0, 5), "Wait. Then run.")
        val print = QuotePrintResponse(quote.publishedAt, 1350, 7, "/print", null,
            CardRecipe(words = words).cardFields(), 1080)
        val post = quote.copy(content = quote.content?.copy(text = null, quotedText = "Stop. Then run.", print = print))

        assertEquals("Wait.", copiedText(post))
    }

    @Test
    fun aVeiledPostWithAPictureIsNeitherCopiedNorDownloadedUntilItIsRevealed() {
        val compose = screen.compose
        val picture = PostMediaResponse(alt = null, colour = 0, height = 300, width = 400, url = "/photos/1")
        val post = socialPost(7, text = "The ending").let {
            it.copy(spoiler = true, content = it.content?.copy(media = listOf(picture)))
        }

        val veil = mutableStateOf<NrVeilReason?>(NrVeilReason.Marked)
        val events = PostMenuEvents({}, {}, {}, {}, {}, {}, download = {})
        val leaving = listOf(R.string.feed_copy_text_label, R.string.common_download).map(compose.activity::getString)

        screen.show { PostMenuSheet(post, veil.value, events, rememberSheetExit {}) }

        compose.onNodeWithText(compose.activity.getString(R.string.common_report)).assertIsDisplayed()
        leaving.forEach { compose.onNodeWithText(it).assertDoesNotExist() }

        compose.runOnIdle { veil.value = null }

        leaving.forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    private fun copiedText(post: SocialPostResponse): String? {
        val compose = screen.compose
        val clipboard = requireNotNull(compose.activity.getSystemService(ClipboardManager::class.java))
        val events = PostMenuEvents({}, {}, {}, {}, {}, {})

        screen.show { PostMenuSheet(post, null, events, rememberSheetExit {}) }

        compose.onNodeWithText(compose.activity.getString(R.string.feed_copy_text_label)).performClick()

        return compose.runOnIdle { clipboard.primaryClip?.getItemAt(0)?.text?.toString() }
    }
}
