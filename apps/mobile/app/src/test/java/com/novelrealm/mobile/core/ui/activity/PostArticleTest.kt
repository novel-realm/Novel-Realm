package com.novelrealm.mobile.core.ui.activity

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.core.graphics.createBitmap
import com.novelrealm.client.model.MentionResponse
import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.client.model.PostGifResponse
import com.novelrealm.client.model.PostMediaResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.favorite.BookLibraryAction
import com.novelrealm.mobile.core.ui.postcaption.postVeil
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.CompletableDeferred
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
class PostArticleTest {
    @get:Rule val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val events = ArticleEvents({}, {}, {}, {}, {}, open = {}, send = {}, share = {})
    private val book = PostBookResponse(novelId = 1, title = "Dracula", coverImageUrl = null, chapterId = null,
        chapterNumber = null, chapterTitle = null, author = "Bram Stoker", chapterRef = null, novelRef = null)

    @Test
    fun aMentionOpensTheReaderAndHoldingItStillOffersThePostActions() {
        val caption = socialPost(7, text = "@Ada")
        val post = caption.copy(content = caption.content?.copy(mentions = listOf(MentionResponse("Ada", "Ada", 12))))
        val opened = mutableListOf<Long>()
        var holds = 0
        val actions = events.copy(member = opened::add, menu = { holds++ })

        compose.setContent { NovelRealmTheme { PostArticle(post, actions) } }

        val words = compose.onNodeWithText("@Ada", useUnmergedTree = true)
        words.performTouchInput { click(Offset(10f, height / 2f)) }
        words.performTouchInput { longClick(Offset(10f, height / 2f)) }

        compose.runOnIdle { assertEquals(listOf(12L) to 1, opened to holds) }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun doubleTappingSelectableWordsOnlyAddsAHeartOnTheOpenedPost() {
        val post = mutableStateOf(socialPost(7, text = "An arrival"))
        val taps = mutableListOf<String>()
        val feed = events.copy(react = {
            taps += "heart"
            post.value = post.value.copy(reacted = true, reactionCount = 1)
        }, open = { taps += "open" })

        val opened = mutableStateOf(false)

        compose.setContent {
            NovelRealmTheme { PostArticle(post.value, if (opened.value) feed.copy(open = null) else feed) }
        }

        val text = compose.onNodeWithText("An arrival", useUnmergedTree = true)
        text.performTouchInput { doubleClick() }
        compose.runOnIdle { assertEquals(listOf("open", "open"), taps) }
        opened.value = true

        repeat(2) {
            text.performTouchInput {
                click()
                advanceEventTime(100)
                click()
            }
        }

        compose.runOnIdle { assertEquals(listOf("open", "open", "heart"), taps) }

        val actions = SemanticsActions.CustomActions
        val caption = compose.onNode(SemanticsMatcher.keyIsDefined(actions))
        caption.assertDoesNotExist()

        post.value = post.value.copy(reacted = false, reactionCount = 0)

        val like = caption.fetchSemanticsNode().config[actions].single()

        assertEquals(context.getString(R.string.ui_post_like_description), like.label)
        compose.runOnIdle { like.action() }
        caption.assertDoesNotExist()
        assertEquals(listOf("open", "open", "heart", "heart"), taps)
    }

    @Test
    fun aBookInsideAnOpenedPostKeepsItsOwnTaps() {
        val post = socialPost(7, text = "A book").copy(book = book)
        val taps = mutableListOf<String>()
        val opened = events.copy(open = null, book = { taps += "book" }, react = { taps += "heart" })

        compose.setContent { NovelRealmTheme { PostArticle(post, opened) } }

        compose.onNodeWithText(book.title).performTouchInput { doubleClick() }
        compose.runOnIdle { assertEquals(listOf("book", "book"), taps) }
    }

    @Test
    fun holdingMyOpenedPostOffersItsActions() {
        val post = socialPost(7, text = "Arrival").copy(mine = true)
        var holds = 0
        val actions = events.copy(open = null, menu = { holds++ })

        compose.setContent { NovelRealmTheme { PostArticle(post, actions) } }

        compose.onNodeWithText("Arrival", useUnmergedTree = true).performTouchInput { longClick() }

        compose.runOnIdle { assertEquals(1, holds) }
    }

    @Test
    fun aMarkedReviewKeepsTheLibraryButtonAndStarsAndTheRevealRestoresItsWordsAndSharing() {
        val caption = socialPost(4, kind = SocialPostKind.REVIEW, text = "Last night")
        val post = caption.copy(book = book, spoiler = true,
            content = caption.content?.copy(reviewText = "The ending", rating = 4))
        val revealed = mutableStateOf(false)
        var added = false
        val actions = events.copy(reveal = { revealed.value = true }, library = BookLibraryAction.Add { added = true })
        val stars = context.resources.getQuantityString(R.plurals.ui_rating_stars_count, 4, 4, 5)

        compose.setContent { NovelRealmTheme { PostArticle(post, actions, veil = post.postVeil(revealed.value)) } }

        compose.onNodeWithText("Last night").assertDoesNotExist()
        compose.onNodeWithText("The ending").assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.common_send_in_message)).assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.common_share)).assertDoesNotExist()
        compose.onNodeWithContentDescription(stars).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.history_add_to_library_description)).performClick()
        compose.runOnIdle { assertEquals(true, added) }

        compose.onNodeWithText(context.getString(R.string.kit_spoiler_reveal_label)).performClick()

        compose.onNodeWithText("Last night").assertIsDisplayed()
        compose.onNodeWithText("The ending").assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.common_share)).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.common_send_in_message)).assertIsDisplayed()
    }

    @Test
    fun aMarkedCardIsPrintedOnlyWhenRevealedAndReplacesTheProtectedChapterHeading() {
        val caption = socialPost(1, kind = SocialPostKind.QUOTE, text = "My pick")
        val post = caption.copy(spoiler = true, book = book.copy(chapterId = 3, chapterNumber = 3,
            chapterTitle = "The castle"), content = caption.content?.copy(quotedText = "An opening"))
        val revealed = mutableStateOf(false)
        val widths = mutableListOf<Int>()
        val print = CompletableDeferred<Unit>()
        val actions = events.copy(reveal = { revealed.value = true }, card = {
            widths += it
            print.await()
            createBitmap(8, 10)
        })

        compose.setContent { NovelRealmTheme { PostArticle(post, actions, veil = post.postVeil(revealed.value)) } }

        compose.onNodeWithText("The castle", substring = true).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.common_chapter_number, "3")).assertIsDisplayed()
        compose.onNodeWithText("Dracula").assertIsDisplayed()
        compose.runOnIdle { assertEquals(emptyList<Int>(), widths) }

        compose.onNodeWithText(context.getString(R.string.kit_spoiler_reveal_label)).performClick()

        val loading = context.getString(R.string.kit_loading_state)
        val slot = compose.onNodeWithContentDescription(loading).fetchSemanticsNode().size
        print.complete(Unit)

        val label = context.getString(R.string.ui_card_quote_description, "An opening")
        val card = compose.onNodeWithContentDescription(label).assertIsDisplayed().fetchSemanticsNode()

        assertEquals(slot, card.size)
        assertEquals(listOf(card.size.width.coerceAtMost(1080)), widths)
        compose.onNodeWithText("Dracula").assertDoesNotExist()
    }

    @Test
    fun aModeratedPostRemainsReadableForItsAuthorAndTheirLongCaptionExpandsInPlace() {
        val post = socialPost(3, text = "Another line\n".repeat(12)).copy(mine = true, takenDown = true, spoiler = true)
        val expand = context.getString(R.string.ui_post_show_more_label)
        var opened = false

        compose.setContent { NovelRealmTheme { PostArticle(post, events.copy(open = { opened = true })) } }

        compose.onNodeWithText(context.getString(R.string.feed_post_moderated_message)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.kit_spoiler_reveal_label)).assertDoesNotExist()
        compose.onNodeWithText(expand).performClick()
        compose.onNodeWithText(expand).assertDoesNotExist()
        compose.runOnIdle { assertEquals(false, opened) }
    }

    @Test
    fun anEditShowsBesideTheTimeButItsGifWaitsForTheRevealAndReservesItsRatio() {
        val gif = PostGifResponse(height = 100, id = null, previewUrl = "/still", url = "/animation", width = 200)
        val caption = socialPost(3, text = "After midnight")
        val post = caption.copy(edited = true, spoiler = true, content = caption.content?.copy(gif = gif))
        val revealed = mutableStateOf(false)
        val actions = events.copy(reveal = { revealed.value = true })
        val suffix = " · " + context.getString(R.string.ui_comment_edited_label)
        val media = context.getString(R.string.ui_composer_gif_description)

        compose.setContent { NovelRealmTheme { PostArticle(post, actions, veil = post.postVeil(revealed.value)) } }

        compose.onNodeWithText(suffix, substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription(media).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.kit_spoiler_reveal_label)).performClick()

        val frame = compose.onNodeWithContentDescription(media, useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().size

        assertEquals(frame.width / 2f, frame.height.toFloat(), 1f)
    }

    @Test
    fun theAvatarAndNameOfferOneNamedProfileLink() {
        val post = socialPost(1, text = "An introduction")
        val profile = context.getString(R.string.common_view_profile)

        compose.setContent { NovelRealmTheme { PostArticle(post, events) } }

        val actions = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()

        assertEquals(1, actions.count { it.config[SemanticsActions.OnClick].label == profile })
        compose.onNodeWithText(post.author.pseudo).assertHasClickAction()
    }

    @Test
    fun tappingTheTimeUnderTheNameOpensThePostAndTappingTheNameOpensTheProfile() {
        val post = socialPost(1, text = "An introduction").copy(edited = true)
        val taps = mutableListOf<String>()
        val actions = events.copy(open = { taps += "post" }, author = { taps += "profile" })
        val suffix = context.getString(R.string.ui_comment_edited_label)

        compose.setContent { NovelRealmTheme { PostArticle(post, actions) } }

        compose.onNodeWithText(suffix, substring = true).performTouchInput { click() }
        compose.onNodeWithText(post.author.pseudo).performTouchInput { click() }

        compose.runOnIdle { assertEquals(listOf("post", "profile"), taps) }
    }

    @Test
    fun eachPhotoOpensAtItsOwnIndexInEveryGrid() {
        val post = socialPost(7, text = "The locations")
        val pictures = List(4) { PostMediaResponse(alt = "Place $it", colour = 0, height = 300, width = 400,
            url = "/photos/$it") }
        val count = mutableIntStateOf(1)
        val opened = mutableListOf<Int>()
        val actions = events.copy(media = { opened += it })

        compose.setContent {
            val content = post.content?.copy(media = pictures.take(count.intValue))

            NovelRealmTheme { PostArticle(post.copy(content = content), actions) }
        }

        for (size in 1..4) {
            count.intValue = size
            repeat(size) { compose.onNodeWithContentDescription("Place $it").performClick() }

            compose.runOnIdle {
                assertEquals((0 until size).toList(), opened)
                opened.clear()
            }
        }
    }
}
