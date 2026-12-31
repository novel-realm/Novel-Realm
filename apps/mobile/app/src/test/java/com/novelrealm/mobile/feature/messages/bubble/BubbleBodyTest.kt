package com.novelrealm.mobile.feature.messages.bubble

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.publication.gifPost
import com.novelrealm.mobile.core.designsystem.shape.NrClusterPosition
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.data.card.shown.CardOrigin
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.ui.date.LocalDay
import com.novelrealm.mobile.core.data.sendto.SendItem
import com.novelrealm.mobile.feature.messages.conversation.testNavigation
import com.novelrealm.mobile.feature.messages.sendto.draft
import com.novelrealm.mobile.feature.messages.thread.SendStatus
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class BubbleBodyTest {
    @get:Rule val compose = createComposeRule()

    private val peer = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Reader")
    private val post = MessagePostResponse(author = null, available = true, bookTitle = "Book", excerpt = "The ending",
        postId = 42, spoiler = true, spoilerHidden = false, thumbnailUrl = null)
    private val message = PendingMessage.from(MessageDraft("")).bubble(1, peer.id).copy(id = 9, post = post)
    private val bubble = BubbleItem(message, false, NrClusterPosition.Single, peer, true,
        LocalDay(LocalDate.of(2026, 12, 19), ZoneOffset.UTC))
    private val opened = mutableListOf<Pair<Long, Boolean>>()
    private val nav = testNavigation.copy(onPost = { id, revealed -> opened += id to revealed })
    private val events = BubbleEvents({}, nav, {}, {}, {})

    @Test
    fun copyingAFailedPostShareKeepsTheAnimationWithTheCaptionAndNote() {
        val draft = SendItem.post(gifPost()).draft().copy(text = "Look")
        val failed = bubble.copy(message = PendingMessage.from(draft).bubble(1, 1),
            mine = true, send = SendStatus.Failed)
        val labels = BubbleCopy(mapOf(R.string.messages_bubble_copy_label to "Copy", R.string.common_retry to "Retry",
            R.string.messages_bubble_edit_label to "Edit", R.string.common_delete to "Delete"))
        val copies = mutableListOf<String>()

        bubbleActions(failed, events.copy(copy = { copies += it }), labels).single { it.label == "Copy" }.onClick()

        assertEquals(listOf("One more chapter\ndance.gif\nLook"), copies)
    }

    @Test
    fun copyingAQuoteTakesOnlyThePrintedWordsAndTheNote() {
        val share = MessageShareResponse(null, 3, 3, null, null, 8, null, "Tides", 9, "Wait. Run.", false, false)
        val print = CardPrint(recipe = CardRecipe(words = CardText(CardRange(0, 5), "Stop. Run.")))
        val quote = bubble.copy(message = message.copy(kind = MessageKind.QUOTE, share = share, post = null,
            text = "Look"), print = print)
        val labels = BubbleCopy(mapOf(R.string.messages_bubble_copy_label to "Copy").withDefault { "Other" })
        val copies = mutableListOf<String>()

        bubbleActions(quote, events.copy(copy = { copies += it }), labels).single { it.label == "Copy" }.onClick()

        assertEquals(listOf("Stop.\nLook"), copies)
    }

    @Test
    fun tappingAQuoteDismissesTheKeyboardBeforeRequestingItsPassage() {
        val share = MessageShareResponse(null, 3, 3, null, null, 8, null, "Tides", 9, "The tide came in.", false, false)
        val quote = bubble.copy(message = message.copy(kind = MessageKind.QUOTE, share = share, post = null))
        val calls = mutableListOf<String>()
        val keyboard = object : SoftwareKeyboardController {
            override fun show() = Unit

            override fun hide() { calls += "hide" }
        }

        val taps = events.copy(nav = nav.copy(onCard = { calls += "open" }))

        compose.setContent {
            NovelRealmTheme {
                CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                    BubbleBody(quote, taps, BubbleControls({}, {}))
                }
            }
        }

        compose.onNode(hasClickAction()).performClick()
        compose.runOnIdle { assertEquals(listOf("hide", "open"), calls) }
    }

    @Test
    fun aChapterOpensItsNovelAndAQuoteOpensItsCard() {
        val book = MessageShareResponse(null, 3, 3, null, null, 8, null, "Tides", null, null, false, false)
        val chapter = message.copy(kind = MessageKind.CHAPTER, share = book, post = null)
        val novels = mutableListOf<CommunityNovel>()
        val cards = mutableListOf<ShownCard>()
        val taps = events.copy(nav = nav.copy(onNovel = { novels += it }, onCard = { cards += it }))

        tapMessage(bubble.copy(message = chapter), taps)
        tapMessage(bubble.copy(message = chapter.copy(kind = MessageKind.QUOTE,
            share = book.copy(quoteId = 9, quoteText = "The tide came in."))), taps)

        assertEquals(listOf(CommunityNovel(8)), novels)
        assertEquals(CardOrigin.Message(message.conversationId, message.id), cards.single().origin)
    }

    @Test
    fun aSharedPostRevealedInTheConversationOpensItsPageRevealed() {
        tapMessage(bubble.copy(revealed = true), events)
        tapMessage(bubble.copy(message = message.copy(post = post.copy(spoiler = false))), events)

        assertEquals(listOf(42L to true, 42L to false), opened)
    }
}
