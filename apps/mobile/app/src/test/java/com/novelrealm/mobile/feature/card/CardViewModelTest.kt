package com.novelrealm.mobile.feature.card

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.api.DirectMessageApi
import com.novelrealm.client.api.QuoteApi
import com.novelrealm.client.model.ChapterRefResponse
import com.novelrealm.client.model.QuoteAnchorResponse
import com.novelrealm.mobile.core.data.card.prints.export.CardExport
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.data.card.prints.styles.CardStyles
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.shown.CardAnchors
import com.novelrealm.mobile.core.data.card.shown.CardAuthor
import com.novelrealm.mobile.core.data.card.shown.CardOrigin
import com.novelrealm.mobile.core.data.card.shown.PlainCards
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.data.card.store.cards.CardStore
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.CardFiles
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import retrofit2.HttpException
import retrofit2.Response

private const val QUOTE = 5L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class CardViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val recipe = CardRecipe(CardStyle.PAGE.look)
    private val chapter = ChapterRefResponse("/9", 9, null, 9, "The quay")
    private val passage = CardPassage("The sea withdrew.", 3, "Tides", null, 9, "The quay", chapterRef = chapter)
    private val source = CardSource(passage, QUOTE, print = CardPrint(id = 1, recipe = recipe))
    private val sent = ShownCard(source, CardOrigin.Message(2, 30))
    private val held = MutableStateFlow<CardPrint?>(null)
    private val io = UnconfinedTestDispatcher()
    private var answer: () -> QuoteAnchorResponse = { throw IOException("offline") }

    @Test
    fun onlyTheLiveCardOffersToCustomizeIt() {
        assertEquals(CardMiddle.CUSTOMIZE, screen(sent.copy(origin = CardOrigin.Quote(QUOTE))).uiState.value.middle)
        assertNull(screen(sent).uiState.value.middle)
        assertNull(screen(sent.copy(origin = CardOrigin.Post(8))).uiState.value.middle)
    }

    @Test
    fun deletingTheQuoteLeavesTheSameFrozenCardWithoutAMiddleButton() {
        answer = { throw HttpException(Response.error<Unit>(HTTP_NOT_FOUND, "".toResponseBody())) }

        val state = screen(sent).uiState.value

        assertNull(state.middle)
        assertNull(state.current?.source?.quoteId)
        assertEquals(source.print, state.current?.source?.print)
    }

    @Test
    fun theMemberSeesTheirLiveCardChangeAndThatOfAnotherStaysAsItWasPublished() {
        val saved = CardPrint(recipe = CardRecipe(CardStyle.HALF.look), local = "saved")
        val own = screen(ShownCard(source, CardOrigin.Quote(QUOTE)))
        val other = screen(ShownCard(source, CardOrigin.Post(8), CardAuthor(4, "Reader", null)))

        held.value = saved

        assertEquals(saved, own.uiState.value.current?.source?.print)
        assertEquals(source.print, other.uiState.value.current?.source?.print)

        held.value = null

        assertEquals(saved, own.uiState.value.current?.source?.print)
    }

    @Test
    fun theStyleOfAnotherIsKeptOnceAndItsButtonSaysSo() {
        val screen = screen(sent.copy(author = CardAuthor(4, "Reader", null)))
        assertEquals(CardMiddle.KEEP, screen.uiState.value.middle)

        repeat(2) { screen.onAction(CardAction.KeepStyle) }

        assertEquals(CardMiddle.KEPT, screen.uiState.value.middle)
        assertNull(screen.uiState.value.notice)
        assertEquals(1, runBlocking { styles.styles.first() }.size)
    }

    @Test
    fun withoutANetworkThePassageOpensOnTheChapterTheCardNames() {
        val screen = screen(sent)

        screen.onAction(CardAction.OpenNovel)

        assertEquals(chapter, (screen.uiState.value.novel as? CommunityChapter)?.ref)
    }

    private val styles by lazy {
        val disk = CardDisk(CardFiles(folder.newFolder(), folder.newFolder()), 1, io, { "Style $it" }) { true }

        CardStyles(disk, { "Style $it" }) {}
    }

    private fun screen(card: ShownCard): CardViewModel {
        val route = CardRoute.of(listOf(card))
        val quotes = object : QuoteApi by unusedApi() {
            override suspend fun anchor(id: Long) = answer()
        }

        val messages = object : DirectMessageApi by unusedApi() {
            override suspend fun anchor(id: Long, messageId: Long, reveal: Boolean?) = answer()
        }

        val store = object : CardStore by unusedApi() {
            override fun card(quoteId: Long): Flow<CardPrint?> = held
        }

        val anchors = CardAnchors(QuoteRepository(quotes),
            SocialPublicationRepository(unusedApi(), unusedApi(), unusedApi(), unusedApi(), unusedApi()),
            MessageRepository(messages, unusedApi()), store)
        val context = RuntimeEnvironment.getApplication()
        val media = CardMediaRepository(context, io)
        val export = CardExport({ error("No picture leaves here") }, PlainCards(media, io), media)

        return CardViewModel(SavedStateHandle(mapOf("cards" to route.cards, "index" to route.index)), anchors,
            styles, export)
    }
}
