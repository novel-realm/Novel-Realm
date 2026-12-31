package com.novelrealm.mobile.feature.reader.chapter

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.ViewModelProvider
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.chapteractivity.PassageLanding
import com.novelrealm.mobile.core.data.chaptertext.ChapterText
import com.novelrealm.mobile.core.data.chaptertext.CommunityLink
import com.novelrealm.mobile.core.data.chaptertext.siteError
import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.passage.passageComment
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.preference.reader.ReaderTheme
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure
import com.novelrealm.mobile.feature.reader.page.Community
import com.novelrealm.mobile.feature.reader.page.NO_CHAPTER_ID
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialViewModel
import com.novelrealm.mobile.feature.reader.session.ChapterCommunity
import com.novelrealm.mobile.feature.reader.session.ViewerChapters
import com.novelrealm.mobile.feature.reader.settings.provideReaderSettings
import com.novelrealm.mobile.feature.reader.style.readerColors
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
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

    private val navigation = readerNavigation()

    @Test
    fun theShareSheetNamesTheChapterByItsNumberOnTheSite() {
        val reading = linked.copy(chapter = linked.chapter?.copy(chapterNumber = 3.5))

        assertEquals("3.5".toBigDecimal(), reading.chapterShare()?.chapterSourceNumber)
    }

    @Test
    fun aChapterOpensOnItsSkeletonUntilItsTextIsRead() {
        screenshots.provideThePanels(NO_CHAPTER_ID)

        screenshots.capture("reader-skeleton") {
            ReaderContent(ReaderUiState(route = ReaderRoute(CHAPTER)), navigation, {})
        }
    }

    @Test
    fun aChapterReadsOnItsPaperWhileItsCommunityConnects() {
        screenshots.provideThePanels(NO_CHAPTER_ID)

        screenshots.capture("reader", { screenshots.compose.onAllNodes(hasText(paragraphs.first()))
            .fetchSemanticsNodes().isNotEmpty() }) {
            ReaderContent(read, navigation, {})
        }
    }

    @Test
    fun aLinkedChapterShowsItsDiscussionUnderItsEnd() {
        screenshots.provideThePanels(SERVER_CHAPTER, comments = listOf(comment))

        screenshots.capture("reader-comments", { screenshots.compose.onAllNodes(hasText("Yanis"))
            .fetchSemanticsNodes().isNotEmpty() }) {
            ReaderContent(linked, navigation, {})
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

        screenshots.provideThePanels(NO_CHAPTER_ID)
        screenshots.show { ReaderContent(state, navigation, actions::add) }
        screenshots.compose.waitForIdle()

        return actions.filterIsInstance<ReaderAction.Read>()
    }

    @Test
    fun anUnavailableSiteUsesTheInkOfEveryPaperEvenInTheDarkApp() {
        val failure = siteError(SiteFailure.DOWN, PAGE).toReaderFailure()
        val paper = mutableStateOf(ReaderTheme.LIGHT)
        val compose = screenshots.compose
        screenshots.provideThePanels(NO_CHAPTER_ID)
        screenshots.show(NrAppearance(true, NrMotion.Instant)) {
            val settings = ReaderSettings(theme = paper.value)

            ReaderContent(read.copy(chapter = null, failure = failure, preferences = settings), navigation, {})
        }

        for (theme in ReaderTheme.entries) {
            paper.value = theme

            val title = text(R.string.reader_site_down_title)
            val node = compose.onNodeWithText(title, substring = true).fetchSemanticsNode()
            val layouts = mutableListOf<TextLayoutResult>()

            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            assertEquals(readerColors(theme).second, layouts.single().layoutInput.style.color)
        }
    }

    @Test
    fun aNeighbourThatFailedIsToldOverTheChapterReadWhichKeepsItsBars() {
        screenshots.provideThePanels(NO_CHAPTER_ID)

        val actions = mutableListOf<ReaderAction>()
        val failure = siteError(SiteFailure.NOT_FOUND, PAGE).toReaderFailure()

        screenshots.show { ReaderContent(read.copy(failure = failure), navigation, { actions += it }) }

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
        screenshots.provideThePanels(NO_CHAPTER_ID)

        val actions = mutableListOf<ReaderAction>()
        val failure = siteError(SiteFailure.NOT_FOUND, PAGE).toReaderFailure()

        screenshots.show { ReaderContent(read.copy(failure = failure), navigation, { actions += it }) }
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

        screenshots.provideThePanels(NO_CHAPTER_ID)
        screenshots.provideReaderSettings()
        screenshots.show {
            CompositionLocalProvider(LocalWindowInfo provides window) { ReaderContent(read, navigation, actions::add) }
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
    fun tryingSeveralTextSizesAndReturningToTheFirstKeepsTheSamePartialLine() {
        val words = paragraphs.joinToString(" ").repeat(8)
        val state = read.copy(chapter = read.chapter?.copy(content = words), opening = ChapterPosition(0, 3953))
        val compose = screenshots.compose
        screenshots.provideThePanels(NO_CHAPTER_ID)

        val store = screenshots.provideReaderSettings()
        screenshots.show {
            val prefs by store.settingsChanges().collectAsStateWithLifecycle(store.settings())

            ReaderContent(state.copy(preferences = prefs), navigation, {})
        }

        val passage = compose.onNodeWithText(words)
        val before = passage.fetchSemanticsNode().positionInRoot.y
        assertTrue(before < 0f)

        passage.performClick()
        compose.onNodeWithContentDescription(text(R.string.reader_bar_settings_description)).performClick()

        val title = text(R.string.reader_settings_text_size_label)
        val sheet = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, text(R.string.reader_style_title))
        compose.onNode(hasScrollToIndexAction() and hasAnyAncestor(sheet))
            .performScrollToNode(hasText(title))
        val slider = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress) and
            hasParent(hasAnyDescendant(hasText(title))))

        for (size in listOf(20f, 24f, 28f, 21f, 17f)) {
            slider.performSemanticsAction(SemanticsActions.SetProgress) {
                it(size - ReaderSettings.FONT_SIZE_RANGE.start)
            }

            compose.waitForIdle()
            assertEquals(size.toInt(), store.settings().fontSize)

            if (size == 28f) assertTrue(passage.fetchSemanticsNode().positionInRoot.y < before)
        }

        compose.onNodeWithContentDescription(text(R.string.common_close)).performClick()
        assertEquals(before, passage.fetchSemanticsNode().positionInRoot.y)
    }

    @Test
    fun aTouchAndAPageMovedWithoutOneKeepTheTimeReadGoing() {
        val content = List(LONG_CHAPTER) { "Ligne $it." }.joinToString("\n")
        val actions = mutableListOf<ReaderAction>()
        val compose = screenshots.compose

        screenshots.provideThePanels(NO_CHAPTER_ID)
        screenshots.show {
            ReaderContent(read.copy(chapter = read.chapter?.copy(content = content)), navigation, actions::add)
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
        screenshots.provideThePanels(SERVER_CHAPTER, thread = listOf(passageComment(id = 1, body = PASSAGE_COMMENT)))

        ViewModelProvider(screenshots.compose.activity)[PassageSocialViewModel::class]
            .onAction(PassageSocialAction.OpenThread(1))

        screenshots.show {
            ReaderContent(linked.copy(preferences = ReaderSettings.DEFAULT.copy(inTextComments = false)),
                navigation, {})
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
        screenshots.provideThePanels(SERVER_CHAPTER)

        val content = List(LONG_CHAPTER) { "Ligne $it." }.joinToString("\n")
        val state = mutableStateOf(linked.copy(route = ReaderRoute(CHAPTER, block = 1),
            chapter = linked.chapter?.copy(content = content)))

        screenshots.show { ReaderContent(state.value, navigation, {}) }
        screenshots.compose.onNodeWithText("Ligne 1.").assertIsDisplayed()

        return state
    }

    private fun text(id: Int) = screenshots.compose.activity.getString(id)
}
