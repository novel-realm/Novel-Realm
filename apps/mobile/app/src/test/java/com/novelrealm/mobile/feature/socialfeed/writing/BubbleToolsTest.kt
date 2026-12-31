package com.novelrealm.mobile.feature.socialfeed.writing

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.novelrealm.client.model.MentionSuggestionResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.composer.DraftImage
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleAction
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleNavigation
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleSheet
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleUiState
import com.novelrealm.mobile.feature.socialfeed.bubblemotion.BubbleMotion
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class BubbleToolsTest {
    @get:Rule val compose = createComposeRule()
    private val navigation = BubbleNavigation({ _, _ -> }, {}) {}

    @Test
    fun aQuoteWithoutACardShowsItsWordsInTheExpandedComposerAndCanBeRemoved() {
        val context = RuntimeEnvironment.getApplication()
        val motion = BubbleMotion().apply { progress = 3f }
        val passage = CardPassage("The night", 3, "Dracula", null, 2, "Arrival")
        val state = BubbleUiState(PostDraft(card = DraftCard(9, passage)))
        val sent = mutableListOf<BubbleAction>()
        val tools = BubbleTools(state, { sent += it }, {}) {}

        compose.setContent { NovelRealmTheme { BubbleAttachments(tools, motion) } }

        compose.onNodeWithContentDescription("The night", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.feed_remove_card_description)).performClick()
        assertEquals(listOf<BubbleAction>(BubbleAction.RemoveCard), sent)
    }

    @Test
    fun dismissingAnAttachmentDrawerKeepsKeyboardFocusOnItsTool() {
        val context = RuntimeEnvironment.getApplication()
        val state = mutableStateOf(BubbleUiState(active = true, ready = true, full = true))
        val motion = BubbleMotion().apply { progress = 3f }
        lateinit var modes: InputModeManager

        compose.setContent {
            modes = LocalInputModeManager.current
            NovelRealmTheme { BubbleEditor(state.value, motion, {}, navigation) }
        }

        val tool = compose.onNodeWithText(context.getString(R.string.feed_tool_novel_label))

        compose.runOnIdle { modes.requestInputMode(InputMode.Keyboard) }
        tool.performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused()

        compose.runOnIdle { state.value = state.value.copy(sheet = BubbleSheet.Book) }
        compose.runOnIdle { state.value = state.value.copy(sheet = null) }

        tool.assertIsFocused()
    }

    @Test
    fun aSpaceKeepsBothShortcutsInTheEmptyBar() {
        val context = RuntimeEnvironment.getApplication()
        val state = BubbleUiState(PostDraft(text = " "), active = true, ready = true)
        val motion = BubbleMotion().apply { progress = 1f }

        compose.setContent { NovelRealmTheme { BubbleEditor(state, motion, {}, navigation) } }

        compose.onNodeWithContentDescription(context.getString(R.string.feed_tool_quote_label)).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.feed_tool_photo_label)).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.feed_bubble_expand_description))
            .assertDoesNotExist()
    }

    @Test
    fun preparingTheFirstPhotoTakesExactlyOneThumbnailRow() {
        val motion = BubbleMotion().apply { progress = 2f }
        val state = mutableStateOf(BubbleUiState(encoding = true))

        compose.setContent {
            NovelRealmTheme {
                val tools = BubbleTools(state.value, {}, {}, {})

                BubbleAttachments(tools, motion, Modifier.testTag("preview"))
            }
        }

        val preview = compose.onNodeWithTag("preview")
        val pending = preview.fetchSemanticsNode().boundsInRoot.height
        val draft = PostDraft(images = listOf(DraftImage("/a", 800, 600)))

        compose.runOnIdle { state.value = BubbleUiState(draft) }
        assertEquals(preview.fetchSemanticsNode().boundsInRoot.height, pending)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theOpenBookOpensTheNovelDrawer() {
        val label = RuntimeEnvironment.getApplication().getString(R.string.feed_tool_novel_label)
        val actions = mutableListOf<BubbleAction>()
        val tools = BubbleTools(BubbleUiState(), actions::add, {}, {})

        compose.setContent { NovelRealmTheme { BubbleToolbar(tools, named = false) } }

        val button = compose.onNodeWithContentDescription(label)
        val pixels = button.captureToImage().toPixelMap()
        val center = pixels.width / 2
        val page = pixels.width / 8
        val middle = pixels.height / 2

        assertEquals(pixels[0, middle], pixels[center - page, middle])
        assertEquals(pixels[0, middle], pixels[center + page, middle])
        assertNotEquals(pixels[0, middle], pixels[center, middle])
        button.performClick()
        assertEquals(listOf(BubbleAction.Open(BubbleSheet.Book)), actions)
    }

    @Test
    fun aDragStillSettlesAfterTheHeaderHasChangedLayout() {
        val label = RuntimeEnvironment.getApplication().getString(R.string.feed_bubble_reduce_description)
        val state = BubbleUiState(PostDraft(text = "Chapter four"), active = true, ready = true, full = true)
        val motion = BubbleMotion().apply { progress = 3f }
        val actions = mutableListOf<BubbleAction>()

        compose.setContent { NovelRealmTheme { BubbleEditor(state, motion, actions::add, navigation) } }

        compose.onNodeWithContentDescription(label).performTouchInput {
            down(center)
            moveBy(Offset(0f, height * 0.5f))
            moveBy(Offset(0f, height * 1.8f))
        }

        compose.waitForIdle()
        compose.onRoot().performTouchInput { up() }

        compose.runOnIdle {
            assertEquals(false, motion.tracking)
            assertEquals(listOf(BubbleAction.Resize(false)), actions.filterIsInstance<BubbleAction.Resize>())
        }
    }

    @Test
    fun stretchingTheEditorKeepsOnePublishButtonAndOnlyTheTwoReadingWidths() {
        val publish = RuntimeEnvironment.getApplication().getString(R.string.common_publish)
        val state = BubbleUiState(PostDraft(text = "Two more chapters and then I will sleep."),
            active = true, ready = true, full = true)
        val motion = BubbleMotion().apply { progress = 2f }

        compose.setContent { NovelRealmTheme { BubbleEditor(state, motion, {}, navigation) } }

        val field = compose.onNode(hasSetTextAction())
        val compact = field.fetchSemanticsNode().boundsInRoot.width

        compose.runOnIdle { motion.progress = 2.25f }
        compose.onAllNodesWithText(publish).assertCountEquals(1)
        assertEquals(compact, field.fetchSemanticsNode().boundsInRoot.width)

        compose.runOnIdle { motion.progress = 3f }

        val full = field.fetchSemanticsNode().boundsInRoot.width

        assertTrue(full > compact)
        compose.runOnIdle { motion.progress = 2.9f }
        compose.onAllNodesWithText(publish).assertCountEquals(1)
        assertEquals(full, field.fetchSemanticsNode().boundsInRoot.width)
    }

    @Test
    fun aSearchHandsTheKeyboardBackOnlyOnceTheEditorOwnsTheWindow() {
        val focused = mutableStateOf(false)
        val window = object : WindowInfo {
            override val isWindowFocused by focused
        }

        val requests = mutableListOf<Boolean>()
        val keyboard = object : SoftwareKeyboardController {
            override fun show() { requests += focused.value }

            override fun hide() = Unit
        }

        val state = mutableStateOf(BubbleUiState(active = true, ready = true, sheet = BubbleSheet.Cards))
        val motion = BubbleMotion().apply { progress = 2f }

        compose.setContent {
            NovelRealmTheme {
                CompositionLocalProvider(
                    LocalWindowInfo provides window,
                    LocalSoftwareKeyboardController provides keyboard,
                ) {
                    BubbleEditor(state.value, motion, {}, navigation)
                }
            }
        }

        compose.runOnIdle { state.value = state.value.copy(sheet = null) }
        compose.runOnIdle { focused.value = true }
        compose.runOnIdle { assertEquals(listOf(true), requests) }
    }

    @Test
    fun theExpandedEditorKeepsTheMentionListAndLocksThePublishedMedia() {
        val context = RuntimeEnvironment.getApplication()
        val draft = PostDraft(text = "Thanks @Ka")
        val options = MentionSuggestionsUiState("Ka", listOf(MentionSuggestionResponse(null, 2, "Kaito", null)))
        val state = BubbleUiState(draft, suggestions = options, active = true, ready = true, full = true,
            entry = BubbleNavigation.Edit(socialPost(9, text = "Thanks").copy(mine = true)))
        val motion = BubbleMotion().apply { progress = 3f }

        compose.setContent { NovelRealmTheme { BubbleEditor(state, motion, {}, navigation) } }

        compose.onNodeWithText("Kaito").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.feed_edit_post_description)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.common_save)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.feed_tool_photo_label)).assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.ui_gif_label)).assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.feed_tool_quote_label)).assertIsNotEnabled()
    }

    @Test
    fun onlyEnabledToolsFireAndTheSpoilerSwitchAnnouncesItsState() {
        val context = RuntimeEnvironment.getApplication()
        val spoiler = mutableStateOf(false)
        val clicks = mutableListOf<String>()

        compose.setContent {
            NovelRealmTheme {
                val passage = CardPassage("The night", 3, "Dracula", null, 2, "Arrival")
                val draft = PostDraft(card = DraftCard(9, passage), spoiler = spoiler.value)
                val tools = BubbleTools(BubbleUiState(draft), { event ->
                    when (event) {
                        is BubbleAction.Open -> clicks += event.sheet.toString()
                        BubbleAction.ToggleSpoiler -> spoiler.value = !spoiler.value
                        else -> Unit
                    }
                }, { clicks += "photo" }) { clicks += "reader" }

                BubbleToolbar(tools, named = true)
            }
        }

        compose.onNodeWithText(context.getString(R.string.feed_tool_photo_label))
            .assertIsNotEnabled().performTouchInput { click() }
        compose.onNodeWithText(context.getString(R.string.feed_tool_quote_label))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).performClick()
        compose.onNodeWithText(context.getString(R.string.feed_tool_novel_label)).assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.ui_gif_label)).assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.feed_tool_reader_label)).performClick()

        val toggle = compose.onNodeWithText(context.getString(R.string.common_spoiler_label))

        toggle.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)).assertIsOff().performClick()
        toggle.assertIsOn().performClick()
        toggle.assertIsOff()
        compose.runOnIdle { assertEquals(listOf("Cards", "reader"), clicks) }
    }
}
