package com.novelrealm.mobile.feature.reader.chapter

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.ViewModelProvider
import com.novelrealm.client.api.ReactionFrequencyApi
import com.novelrealm.client.model.FrequentReactionResponse
import com.novelrealm.client.model.GifAvailabilityResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.chapteractivity.PassageLanding
import com.novelrealm.mobile.core.data.chaptertext.ChapterText
import com.novelrealm.mobile.core.data.chaptertext.CommunityLink
import com.novelrealm.mobile.core.data.chaptertext.siteError
import com.novelrealm.mobile.core.data.discussion.CommentRepository
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.discussion.FakeChapterCommentApi
import com.novelrealm.mobile.core.data.discussion.FakeChapterCommentFeedbackApi
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.discussion.chapterCommentPage
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.emoji.EmojiCatalogStore
import com.novelrealm.mobile.core.data.emoji.ReactionFrequencyStore
import com.novelrealm.mobile.core.data.emoji.ReactionPaletteRepository
import com.novelrealm.mobile.core.data.live.chapterLiveRepository
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.data.passage.FakePassageActivityApi
import com.novelrealm.mobile.core.data.passage.FakePassageCommentApi
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.passage.passageComment
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsViewModel
import com.novelrealm.mobile.feature.reader.comment.discussion.commentsKey
import com.novelrealm.mobile.feature.reader.page.Community
import com.novelrealm.mobile.feature.reader.page.NO_CHAPTER_ID
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialViewModel
import com.novelrealm.mobile.feature.reader.passage.text.passagesKey
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteViewModel
import com.novelrealm.mobile.feature.reader.quote.creation.quotesKey
import com.novelrealm.mobile.feature.reader.reaction.ReactionPaletteViewModel
import com.novelrealm.mobile.feature.reader.reactors.ReactorsViewModel
import com.novelrealm.mobile.feature.reader.session.ChapterCommunity
import com.novelrealm.mobile.feature.reader.session.ViewerChapters
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val NOVEL = 1L
private const val CHAPTER = 12L
private const val SERVER_CHAPTER = 512L
private const val PASSAGE_COMMENT = "La lanterne du nord, encore."
private const val LONG_CHAPTER = 400
private const val FAR_BLOCK = 350
private const val PAGE = "https://chikari.moe/novels/la-vigie/2"

// The keys ReactionPalettePanel and ReactorsPanel ask their view models with.
private const val PALETTE = "reader-reaction-palette"
private val REACTORS = listOf("chapter-reactors", "passage-reactors")

/** A chapter in the reader, on the default paper and type: opening, read, and read near its discussion once linked. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ReaderScreenScreenshotTest {
    @get:Rule val screenshots = ScreenshotRule()

    private val paragraphs = listOf(
        "La marée montait sur les quais d’Ardent quand Maëlle referma le registre du port.",
        "Depuis trois nuits, les lanternes de la tour s’éteignaient une à une, sans que personne ne les touche. Le " +
            "gardien jurait n’avoir rien vu, et les pêcheurs commençaient à éviter la passe nord.",
        "Elle descendit l’escalier de pierre, le registre sous le bras, et s’arrêta sur la dernière marche. Une " +
            "barque attendait, amarrée là où aucune barque n’aurait dû se trouver.",
        "« Vous arrivez tard », dit une voix depuis l’ombre du ponton.",
    )

    private val chapters = listOf("La passe nord", "Le retour", "Les lanternes").mapIndexed { index, title ->
        networkChapter(NOVEL, CHAPTER.toInt() - 1 + index).copy(id = CHAPTER - 1 + index, name = title)
    }

    private val comment = chapterComment(1, "Cette dernière phrase, j’en ai eu des frissons.").copy(
        createdAt = "2024-11-02T18:30:00Z", updatedAt = "2024-11-02T18:30:00Z", pseudo = "Yanis", userId = 3,
        likes = 4)

    private val read = ReaderUiState(
        route = ReaderRoute(CHAPTER),
        isLoading = false,
        chapter = ChapterText(CHAPTER, NOVEL, CHAPTER.toDouble(), chapters[1].name, paragraphs.joinToString("\n")),
        novel = ReaderNovel(1, "Les Marées d’Ardent", "Inès Morvan", null),
        viewer = ViewerChapters(chapters[1], chapters[0], chapters[2], rank = 12, count = 40),
    )

    private val linked = read.copy(community = ChapterCommunity(Community.READY,
        CommunityLink(serverChapterId = SERVER_CHAPTER, serverChapterNumber = CHAPTER, serverNovelId = NOVEL)))

    @Test
    fun aChapterOpensOnItsSkeletonUntilItsTextIsRead() {
        provideThePanels(NO_CHAPTER_ID)

        screenshots.capture("reader-skeleton") {
            ReaderContent(ReaderUiState(route = ReaderRoute(CHAPTER)), {})
        }
    }

    @Test
    fun aChapterReadsOnItsPaperWhileItsCommunityConnects() {
        provideThePanels(NO_CHAPTER_ID)

        screenshots.capture("reader", { screenshots.compose.onAllNodes(hasText(paragraphs.first()))
            .fetchSemanticsNodes().isNotEmpty() }) {
            ReaderContent(read, {})
        }
    }

    @Test
    fun aLinkedChapterShowsItsDiscussionUnderItsEnd() {
        provideThePanels(SERVER_CHAPTER)

        screenshots.capture("reader-comments", { screenshots.compose.onAllNodes(hasText("Yanis"))
            .fetchSemanticsNodes().isNotEmpty() }) {
            ReaderContent(linked, {})
        }
    }

    @Test
    fun aChapterThatShowsWholeIsReadAsItOpens() {
        assertEquals(listOf<ReaderAction>(ReaderAction.Read(CHAPTER, ChapterPosition.START, 100)), readsOf(read))
    }

    @Test
    fun aChapterWhoseEndIsBelowTheScreenIsNotReadAsItOpens() {
        val long = checkNotNull(read.chapter).copy(content = List(12) { paragraphs[1] }.joinToString("\n"))

        assertEquals(emptyList<ReaderAction>(), readsOf(read.copy(chapter = long)))
    }

    @Test
    fun aChapterOpenedForACommentIsNotReadHoweverShort() {
        assertEquals(emptyList<ReaderAction>(), readsOf(read.copy(route = ReaderRoute(CHAPTER, commentId = 1))))
    }

    /** What the page of [state] tells it read, once it opened and before the member moved it. */
    private fun readsOf(state: ReaderUiState): List<ReaderAction> {
        val actions = mutableListOf<ReaderAction>()

        provideThePanels(NO_CHAPTER_ID)
        screenshots.show { ReaderContent(state, actions::add) }
        screenshots.compose.waitForIdle()

        return actions.filterIsInstance<ReaderAction.Read>()
    }

    @Test
    fun aNeighbourThatFailedIsToldOverTheChapterReadWhichKeepsItsBars() {
        provideThePanels(NO_CHAPTER_ID)

        val actions = mutableListOf<ReaderAction>()
        val failure = siteError(SiteFailure.NOT_FOUND, PAGE).toReaderFailure()

        screenshots.show { ReaderContent(read.copy(failure = failure), { actions += it }) }

        val compose = screenshots.compose

        compose.onNodeWithText(text(R.string.reader_site_not_found_title)).assertIsDisplayed()
        compose.onNodeWithText(paragraphs.last()).performClick()
        compose.onNodeWithContentDescription(text(R.string.reader_bar_settings_description)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.reader_site_open_webview_label)).performClick()
        compose.onNodeWithText(text(R.string.common_retry)).performClick()

        assertTrue(actions.containsAll(listOf(ReaderAction.OpenWebView(PAGE), ReaderAction.Retry)))
    }

    @Test
    fun aDragOnAPageThatFitsTheScreenTakesTheFailureOfItsNeighbourAway() {
        provideThePanels(NO_CHAPTER_ID)

        val actions = mutableListOf<ReaderAction>()
        val failure = siteError(SiteFailure.NOT_FOUND, PAGE).toReaderFailure()

        screenshots.show { ReaderContent(read.copy(failure = failure), { actions += it }) }
        screenshots.compose.onNodeWithText(paragraphs.last()).performClick()

        assertFalse(ReaderAction.DismissFailure in actions)

        screenshots.compose.onNodeWithText(paragraphs[1]).performTouchInput { swipeUp() }

        assertTrue(ReaderAction.DismissFailure in actions)
    }

    @Test
    fun theTimeReadStopsUnderThePanelsOfThePageAndUnderAWindowOverTheReader() {
        val focus = mutableStateOf(true)
        val window = object : WindowInfo {
            override val isWindowFocused: Boolean by focus
        }

        val actions = mutableListOf<ReaderAction>()
        val compose = screenshots.compose

        provideThePanels(NO_CHAPTER_ID)
        screenshots.show {
            CompositionLocalProvider(LocalWindowInfo provides window) { ReaderContent(read, actions::add) }
        }

        compose.onNodeWithText(paragraphs.last()).performClick()

        listOf(false, true).forEach {
            focus.value = it
            compose.waitForIdle()
        }

        compose.onNodeWithContentDescription(text(R.string.reader_bar_settings_description)).performClick()
        compose.waitForIdle()

        assertEquals(listOf(false, true, false, true),
            actions.filterIsInstance<ReaderAction.Covered>().map { it.covered })
    }

    @Test
    fun aTouchAndAPageMovedWithoutOneKeepTheTimeReadGoing() {
        val content = List(LONG_CHAPTER) { "Ligne $it." }.joinToString("\n")
        val actions = mutableListOf<ReaderAction>()
        val compose = screenshots.compose

        provideThePanels(NO_CHAPTER_ID)
        screenshots.show {
            ReaderContent(read.copy(chapter = read.chapter?.copy(content = content)), actions::add)
        }

        val moved = listOf(
            { compose.onNodeWithText("Ligne 1.").performClick() },
            { compose.onNode(hasScrollToIndexAction()).performScrollToIndex(FAR_BLOCK) },
        ).map { move ->
            compose.waitForIdle()
            actions.clear()
            move()
            compose.waitForIdle()
            ReaderAction.Moved in actions
        }

        assertEquals(listOf(true, true), moved)
    }

    @Test
    fun theThreadOfAPassageShowsItsCommentsWithThoseOfTheTextTurnedOff() {
        provideThePanels(SERVER_CHAPTER)

        ViewModelProvider(screenshots.compose.activity)[passagesKey(SERVER_CHAPTER), PassageSocialViewModel::class]
            .onAction(PassageSocialAction.OpenThread(1))

        screenshots.show {
            ReaderContent(linked.copy(preferences = ReaderSettings.DEFAULT.copy(inTextComments = false)), {})
        }

        screenshots.compose.onNodeWithText(PASSAGE_COMMENT).assertIsDisplayed()
    }

    @Test
    fun aPassageLocatedAwayFromItsIndexBringsThePageToIt() {
        val state = showOpenedOnAPassage()

        state.value = state.value.copy(passage = farAway)

        screenshots.compose.onNodeWithText("Ligne $FAR_BLOCK.").assertIsDisplayed()
    }

    @Test
    fun aPassageLocatedOnceTheMemberReadOnLeavesThePageWhereTheyAre() {
        val state = showOpenedOnAPassage()

        screenshots.compose.onRoot().performTouchInput { swipeUp() }

        val reading = screenshots.compose.onAllNodes(hasText("Ligne ", substring = true)).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.Text] to it.boundsInRoot }

        state.value = state.value.copy(passage = farAway)

        screenshots.compose.onAllNodes(hasText("Ligne $FAR_BLOCK.")).assertCountEquals(0)
        assertEquals(reading, screenshots.compose.onAllNodes(hasText("Ligne ", substring = true))
            .fetchSemanticsNodes().map { it.config[SemanticsProperties.Text] to it.boundsInRoot })
    }

    private val farAway = PassageLanding.Found(FAR_BLOCK, StoredAnchor(1, "a1b2"))

    /** A long chapter opened on its paragraph 1, whose passage the server has not located yet. */
    private fun showOpenedOnAPassage(): MutableState<ReaderUiState> {
        provideThePanels(SERVER_CHAPTER)

        val content = List(LONG_CHAPTER) { "Ligne $it." }.joinToString("\n")
        val state = mutableStateOf(linked.copy(route = ReaderRoute(CHAPTER, block = 1),
            chapter = linked.chapter?.copy(content = content)))

        screenshots.show { ReaderContent(state.value, {}) }
        screenshots.compose.onNodeWithText("Ligne 1.").assertIsDisplayed()

        return state
    }

    private fun text(id: Int) = screenshots.compose.activity.getString(id)

    /** The view models of the panels over the text of the chapter [chapterId], each over fakes. */
    private fun provideThePanels(chapterId: Long) {
        val scope = CoroutineScope(Dispatchers.Main)
        val composer = DiscussionComposerStore(
            userRepository(FakeProfileApi().apply { onMe = { throw IOException("offline") } }),
            GifRepository(FakeGifApi().apply { onAvailability = { GifAvailabilityResponse(false) } }),
            scope,
            signedInGifFavorites(),
        )

        val updates = DiscussionUpdatesRepository(chapterLiveRepository(scope = scope), notificationRepository())
        val anchors = AnchorRepository(FakeAnnotationAnchorApi())
        val passages = PassageRepository(FakePassageActivityApi(), FakePassageCommentApi().apply {
            onThread = { listOf(passageComment(id = 1, body = PASSAGE_COMMENT)) }
        })

        val comments = CommentRepository(
            FakeChapterCommentApi().apply { onList = { _, _ -> chapterCommentPage(listOf(comment)) } },
            FakeChapterCommentFeedbackApi())

        screenshots.provide(ChapterQuoteViewModel::class.java,
            ChapterQuoteViewModel(chapterId, QuoteRepository(FakeQuoteApi(), unusedApi()), anchors),
            quotesKey(chapterId))
        screenshots.provide(PassageSocialViewModel::class.java, PassageSocialViewModel(chapterId, passages, updates,
            composer, anchors), passagesKey(chapterId))
        screenshots.provide(ChapterCommentsViewModel::class.java, ChapterCommentsViewModel(chapterId, comments,
            updates, composer), commentsKey(chapterId))
        REACTORS.forEach {
            screenshots.provide(ReactorsViewModel::class.java, ReactorsViewModel(comments, passages), it)
        }

        val context = screenshots.compose.activity
        val frequencies = object : ReactionFrequencyApi {
            override suspend fun frequent(limit: Int?) = emptyList<FrequentReactionResponse>()
        }

        screenshots.provide(ReactionPaletteViewModel::class.java, ReactionPaletteViewModel(ReactionPaletteRepository(
            frequencies, EmojiCatalogStore(context, Dispatchers.Main), ReactionFrequencyStore(context))), PALETTE)
    }
}
