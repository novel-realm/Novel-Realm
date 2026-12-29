package com.novelrealm.mobile.feature.reader.chapter

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val QUOTE = 6L
private const val SERVER_NOVEL = 50L
private const val SERVER_CHAPTER = 500L

/** The quote whose card the reader opens: the route's, asked for once, or one the member picks in their drawer. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ReaderViewModelQuoteTest {

    @get:Rule val main = MainDispatcherRule()

    private val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })

    private lateinit var bed: ReaderTestbed
    private lateinit var chapters: List<Chapter>

    private suspend fun TestScope.seed() {
        bed = ReaderTestbed.open(this, main.dispatcher)
        chapters = bed.database.chapters(bed.database.novel().id, 2).sortedByDescending { it.sourceOrder }
    }

    @Test
    fun theQuoteOfTheRouteIsAskedForOnceEvenAfterTheDeathOfTheProcess() = runTest(main.dispatcher) {
        seed()

        val saved = SavedStateHandle(mapOf("chapterId" to chapters[0].id, "quoteId" to QUOTE))
        val viewModel = bed.viewModel(saved, session)

        assertEquals(QUOTE, viewModel.uiState.value.askedQuoteId)

        viewModel.onAction(ReaderAction.QuoteOpened)

        assertNull(viewModel.uiState.value.askedQuoteId)
        assertNull(bed.viewModel(saved, session).uiState.value.askedQuoteId)
    }

    @Test
    fun aQuoteWhosePassageIsGoneOpensItsChapterWithANoticeAndNeitherThreadNorCard() = runTest(main.dispatcher) {
        seed()
        session.onAuthenticated("token", "reader", 1L)
        bed.link(chapters[0], SERVER_NOVEL, SERVER_CHAPTER)

        val gone = StoredAnchor(1, "a1", "b2", "c3").encode()
        val state = bed.viewModel(SavedStateHandle(mapOf("chapterId" to chapters[0].id, "block" to 1,
            "anchor" to gone, "quoteId" to QUOTE)), session).uiState.value

        assertEquals(UiText.Resource(R.string.reader_quote_moved_notice), state.notices.single().message)
        assertNull(state.thread)
        assertNull(state.askedQuoteId)
    }

    @Test
    fun aQuoteStillWaitedForIsForgottenWithTheChapterItWasPickedIn() = runTest(main.dispatcher) {
        seed()

        val viewModel = bed.viewModel(chapters[0].id, session)

        viewModel.onAction(ReaderAction.OpenQuote(QUOTE))

        assertEquals(QUOTE, viewModel.uiState.value.askedQuoteId)

        viewModel.onAction(ReaderAction.OpenNext)

        assertEquals(chapters[1].id, viewModel.uiState.value.chapter?.id)
        assertNull(viewModel.uiState.value.askedQuoteId)
    }
}
