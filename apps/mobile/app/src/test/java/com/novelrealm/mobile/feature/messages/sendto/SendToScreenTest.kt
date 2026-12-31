package com.novelrealm.mobile.feature.messages.sendto

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.messageoutbox.FakeMessageServer
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxFixture
import com.novelrealm.mobile.core.data.messages.ConversationServices
import com.novelrealm.mobile.core.data.messages.MessagePagingFixture
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.sendto.QuoteShareActions
import com.novelrealm.mobile.core.ui.sendto.Recipient
import com.novelrealm.mobile.core.data.sendto.SendItem
import com.novelrealm.mobile.core.data.sendto.SendRequest
import com.novelrealm.mobile.core.data.sendto.SendStart
import com.novelrealm.mobile.core.data.sendto.SendToForm
import com.novelrealm.mobile.feature.messages.sharing.MessageCardNavigation
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class SendToScreenTest {
    @get:Rule(order = 0) val folder = TemporaryFolder()
    @get:Rule(order = 1) val compose = createComposeRule()

    private val item = SendItem.Share(CardPassage("A passage", 5, "Dracula", null, 3, "The castle").messageShare(17))
    private val kaito = Recipient(4, "Kaito", null, conversationId = 8)
    private val margaux = Recipient(2, "Margaux", null)
    private val models = mutableListOf<SendToViewModel>()
    private val covered = mutableStateOf(false)

    @Test
    @Config(qualifiers = "fr-rFR-w568dp-h160dp-land-xhdpi")
    fun theNoteAndSendButtonRemainReachableInTheSpaceAboveTheLandscapeKeyboard() {
        compose.setContent { NovelRealmTheme { SendTo(SendRequest(item, SendStart.Pick(kaito))) } }
        compose.runOnIdle { models.single().onAction(SendToAction.Note("Still here")) }

        compose.onNodeWithText("Still here").performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("Envoyer") and hasClickAction()).performScrollTo()
            .assertIsDisplayed().assertHeightIsAtLeast(NrSize.touch)
    }

    @Test
    fun resizingWhileWritingANoteKeepsTheCursorOutOfTheRecipientSearch() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { NovelRealmTheme { SendTo(SendRequest(item, SendStart.Search)) } }
        compose.runOnIdle {
            listOf(SendToAction.Search("Kai"), SendToAction.Toggle(kaito), SendToAction.Note("Moon"))
                .forEach(models.single()::onAction)
        }

        compose.onNodeWithText("Moon").performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused()
        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Moon").assertIsFocused()
        compose.onNodeWithText("Kai").assertExists()
    }

    @Test
    fun aNotificationCoversTheSendSheetUntilBackReturnsToTheDraft() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { NovelRealmTheme { SendTo(SendRequest(item, SendStart.Pick(kaito))) } }
        compose.runOnIdle { models.single().onAction(SendToAction.Note("Still here")) }
        compose.onNodeWithText("Still here").assertIsDisplayed()

        covered.value = true
        compose.onNodeWithText("Still here").assertDoesNotExist()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Still here").assertDoesNotExist()

        covered.value = false
        compose.onNodeWithText("Still here").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(kaito.id), models.last().uiState.value.picked.map { it.id }) }
    }

    @Test
    fun thePreviewReadsThePrintedCorrectionAndKeepsTheSpoilerMark() {
        val words = "The corrected words"
        val print = CardPrint(id = 9, imageUrl = "/print", recipe = CardRecipe(words = CardText(rewrite = words)))
        val received = SendItem.Share(item.card.copy(spoiler = true), print, quoteMessageId = 42)

        compose.setContent { NovelRealmTheme { SendTo(SendRequest(received, SendStart.Pick(kaito))) } }

        compose.onNodeWithContentDescription(words, substring = true).assertExists()
        compose.onNodeWithContentDescription(text(R.string.common_spoiler_label)).assertIsNotEnabled()
    }

    @Test
    fun aSearchGivesThePeopleTheRoomOfTheItem() {
        val preview = "A passage"

        compose.setContent { NovelRealmTheme { SendTo(SendRequest(item)) } }
        compose.onNodeWithContentDescription(preview, substring = true).assertExists()

        compose.runOnIdle { models.single().onAction(SendToAction.Search("Kai")) }
        compose.onNodeWithContentDescription(preview, substring = true).assertDoesNotExist()
        compose.onNodeWithText("Kai").assertIsDisplayed()

        compose.runOnIdle { models.single().onAction(SendToAction.Search("")) }
        compose.onNodeWithContentDescription(preview, substring = true).assertExists()
    }

    @Test
    fun choosingSomeoneFromSearchBringsBackThePreviewWithTheKeyboardClosed() {
        compose.setContent { NovelRealmTheme { SendTo(SendRequest(item, SendStart.Search)) } }

        val preview = compose.onNodeWithContentDescription("A passage", substring = true)
        preview.assertDoesNotExist()

        compose.runOnIdle {
            models.single().onAction(SendToAction.Search("Kai"))
            models.single().onAction(SendToAction.Toggle(kaito))
        }

        preview.assertIsDisplayed()
        compose.onNodeWithText("Kai").assertIsDisplayed()

        compose.runOnIdle { models.single().onAction(SendToAction.Search("")) }
        preview.assertIsDisplayed()
    }

    @Test
    fun theShareSheetGoesOnToTheSearchWithoutClosing() {
        var request by mutableStateOf(SendRequest(item, SendStart.Destinations()))

        compose.setContent { NovelRealmTheme { SendTo(request) } }
        compose.waitForIdle()

        val sheet = ShadowDialog.getLatestDialog()
        request = request.copy(start = SendStart.Search)
        compose.onNodeWithContentDescription(text(R.string.messages_mailbox_search_description)).assertIsFocused()

        assertSame(sheet, ShadowDialog.getLatestDialog())
        assertTrue(sheet.isShowing)
    }

    @Test
    fun aFormClosedWithTheAppComesBackAsItWasLeft() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { NovelRealmTheme { SendTo(SendRequest(item, SendStart.Pick(kaito))) } }

        compose.runOnIdle {
            listOf(SendToAction.Toggle(kaito), SendToAction.Toggle(margaux), SendToAction.Note("Chapter 3"),
                SendToAction.ToggleSpoiler).forEach(models.single()::onAction)
        }

        restoration.emulateSavedInstanceStateRestore()

        compose.runOnIdle {
            val form = models.last().uiState.value

            assertEquals(2, models.size)
            assertEquals(listOf(margaux.id), form.picked.map { it.id })
            assertEquals("Chapter 3", form.note)
            assertTrue(form.spoiler)
        }
    }

    @Test
    fun theShareSheetLeadsToAFriendToTheSearchToTheFeedAndToAnotherApp() {
        val led = mutableListOf<String>()
        val share = QuoteShareActions(send = { led += it?.pseudo ?: "search" }, feed = { led += "feed" },
            other = { led += "other app" })
        val labels = listOf(R.string.quote_share_search_label, R.string.feed_publish_to_feed_label,
            R.string.quote_share_other_label).map(::text)

        compose.setContent { NovelRealmTheme { SendTo(SendRequest(item, SendStart.Destinations()), share) } }

        (listOf(margaux.pseudo) + labels).forEach { compose.onNodeWithText(it).performClick() }

        compose.runOnIdle { assertEquals(listOf(margaux.pseudo, "search", "feed", "other app"), led) }
    }

    private fun text(id: Int) = RuntimeEnvironment.getApplication().getString(id)

    @Composable
    private fun SendTo(request: SendRequest, share: QuoteShareActions = QuoteShareActions({}, {}, {})) {
        val form = SendToForm(request, covered.value)
        val cards = MessageCardNavigation({ error("no library") }, { null })
        val navigation = SendToNavigation(cards, share, {}, {})

        SendToScreen(form, navigation, viewModel = viewModel(rememberViewModelStoreOwner()) {
            model().also { models += it }
        })
    }

    private fun model(): SendToViewModel {
        val pages = MessagePagingFixture()
        val outbox = MessageOutboxFixture(CoroutineScope(Dispatchers.Main), folder.newFolder(), FakeMessageServer())

        return SendToViewModel(ConversationServices(pages.directory, pages.conversations, outbox.outbox()))
    }
}
