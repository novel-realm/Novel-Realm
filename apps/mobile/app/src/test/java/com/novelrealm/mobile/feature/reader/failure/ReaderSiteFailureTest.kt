package com.novelrealm.mobile.feature.reader.failure

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.chaptertext.extensionError
import com.novelrealm.mobile.core.data.chaptertext.siteError
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure
import com.novelrealm.mobile.feature.reader.chapter.ReaderAction
import com.novelrealm.mobile.feature.reader.chapter.ReaderFailure
import com.novelrealm.mobile.feature.reader.chapter.failureMessage
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PAGE = "https://chikari.moe/novels/la-vigie/2"
private const val SERVER_ERROR = 500

/** The reader says why the site of a chapter gave no text, in French here, and offers the WebView where it helps. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ReaderSiteFailureTest {
    @get:Rule val screen = ScreenshotRule()

    private val actions = mutableListOf<ReaderAction>()

    private fun show(failure: ReaderSiteFailure) {
        screen.show {
            val message = failureMessage(ReaderFailure(UiText.Raw(""), failure)) { actions += it }

            NrScreen(NrFrame.Detail(), NrScreenFeedback(NrPhase.Error(message))) {}
        }
    }

    private fun text(id: Int) = screen.compose.activity.getString(id)

    // The title and the detail of the message read as one text.
    private fun message(title: Int, detail: Int) = screen.compose.onNodeWithText("${text(title)}\n${text(detail)}")

    @Test
    fun aCheckOfCloudflareOpensThePageOfTheChapterInTheWebView() {
        show(ReaderSiteFailure(SiteFailure.CHALLENGE, PAGE))

        message(R.string.reader_site_challenge_title, R.string.error_site_cloudflare_message).assertIsDisplayed()
        screen.compose.onNodeWithText("Ouvrir dans la WebView").performClick()
        screen.compose.onNodeWithText(text(R.string.common_retry)).performClick()

        assertEquals(listOf(ReaderAction.OpenWebView(PAGE), ReaderAction.Retry), actions)
    }

    @Test
    fun eachFailureOfTheSiteSaysWhatTheMemberCanDo() {
        show(ReaderSiteFailure(SiteFailure.LOCKED, PAGE))

        message(R.string.reader_site_locked_title, R.string.reader_site_locked_message).assertIsDisplayed()
        screen.compose.onNodeWithText("Ouvrir dans la WebView").assertIsDisplayed()
        assertEquals("Chapitre verrouillé", text(R.string.reader_site_locked_title))
    }

    @Test
    fun aChapterWhoseTextWasNotFoundSaysSoAndOffersItsPage() {
        show(ReaderSiteFailure(SiteFailure.NO_TEXT, PAGE))

        message(R.string.reader_site_no_text_title, R.string.reader_site_no_text_message).assertIsDisplayed()
        screen.compose.onNodeWithText("Ouvrir dans la WebView").assertIsDisplayed()
        assertEquals("Aucun texte trouvé", text(R.string.reader_site_no_text_title))
    }

    @Test
    fun aFailureWithoutAPageOffersNoWebView() {
        show(ReaderSiteFailure(SiteFailure.NOT_FOUND, null))

        message(R.string.reader_site_not_found_title, R.string.reader_site_not_found_message).assertIsDisplayed()
        screen.compose.onNodeWithText(text(R.string.reader_site_open_webview_label)).assertDoesNotExist()
    }

    @Test
    fun anExtensionSaysWhatIsWrongInTheWordsOfItsAuthor() {
        show(checkNotNull(extensionError(PAGE, "Buy this chapter on the site").readerSiteFailure()))

        screen.compose.onNodeWithText("Buy this chapter on the site", substring = true).assertIsDisplayed()
        screen.compose.onNodeWithText("Ouvrir dans la WebView").assertIsDisplayed()
    }

    @Test
    fun onlyAFailureOfTheSiteIsReadAsOne() {
        val site = siteError(SiteFailure.RATE_LIMITED, PAGE).readerSiteFailure()

        assertEquals(ReaderSiteFailure(SiteFailure.RATE_LIMITED, PAGE), site)
        assertNull(ApiResult.Error(SERVER_ERROR, "").readerSiteFailure())
    }
}
