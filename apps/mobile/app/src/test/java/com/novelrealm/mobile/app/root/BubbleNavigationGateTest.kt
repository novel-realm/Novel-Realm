package com.novelrealm.mobile.app.root

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.app.shell.SHELL_PLACE
import com.novelrealm.mobile.app.shell.ShellPlace
import com.novelrealm.mobile.app.shell.ShellRoute
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.data.shade.AlertPlace
import com.novelrealm.mobile.core.data.shade.PushTarget
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.backstack.EntryHandles
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleAction
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleNavigation
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleScreen
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleViewModel
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleViewModelBaseTest
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
internal class BubbleNavigationGateTest : BubbleViewModelBaseTest() {
    @get:Rule val compose = createComposeRule()

    private val stack = RouteStack(mutableStateListOf<NavKey>(ShellRoute), EntryHandles())
    private val link = mutableStateOf<String?>(null)
    private val target = mutableStateOf<PushTarget?>(null)
    private lateinit var writer: BubbleViewModel

    private fun writing(entry: BubbleNavigation.Entry): StateRestorationTester {
        val navigation = BubbleNavigation({ _, _ -> }, {}) {}
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            val current = remember { model(null).also { writer = it } }
            NovelRealmTheme { BubbleScreen(navigation, 0, current) {} }
        }

        compose.runOnIdle { writer.onAction(BubbleAction.Start(entry)) }

        return restoration
    }

    @Test
    fun theOpenBubbleRestoresTheCurrentDraftWithoutReattachingARemovedReview() {
        val restoration = writing(sharedReview())
        compose.runOnIdle {
            writer.onAction(BubbleAction.RemoveReview)
            writer.onAction(BubbleAction.Write("One more page"))
            writer.onAction(BubbleAction.Resize(true))
        }

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("One more page").assertIsDisplayed()
        assertTrue(writer.uiState.value.full)
        assertNull(writer.uiState.value.draft.reviewId)

        compose.runOnIdle { writer.onAction(BubbleAction.Close) }
        restoration.emulateSavedInstanceStateRestore()

        assertFalse(writer.uiState.value.active)
        assertEquals("One more page", kept()?.text)
    }

    @Test
    fun anEditReturnsToTheSamePostAndLeavesTheNewDraftAlone() {
        drafts().save(PostDraft(text = "New post"))

        val note = socialPost(3, text = "Published").let { it.copy(author = it.author.copy(id = 7), mine = true) }
        val restoration = writing(BubbleNavigation.Edit(note))
        compose.runOnIdle { writer.onAction(BubbleAction.Write("Revised")) }

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Revised").assertIsDisplayed()
        assertEquals(note, writer.uiState.value.original)
        assertEquals("New post", kept()?.text)
    }

    @Test
    fun aCorrectionReturnsToItsOutboxRowAndPublishingClosesIt() {
        offline = true

        val failed = PostDraft(text = "First attempt")
        outbox.send(failed)

        val restoration = writing(BubbleNavigation.Outbox(failed.key))
        compose.runOnIdle { writer.onAction(BubbleAction.Write("Revised")) }

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Revised").assertIsDisplayed()
        assertTrue(writer.uiState.value.correcting)
        assertEquals(failed.key, writer.uiState.value.draft.key)

        offline = false
        compose.runOnIdle { writer.onAction(BubbleAction.Publish) }
        restoration.emulateSavedInstanceStateRestore()

        assertFalse(writer.uiState.value.active)
        assertEquals(listOf("First attempt", "Revised"), received)
    }

    @Test
    fun anotherMemberDoesNotInheritTheOpenEditor() {
        val restoration = writing(BubbleNavigation.Feed)
        compose.runOnIdle { writer.onAction(BubbleAction.Write("Private draft")) }

        account = 8L
        restoration.emulateSavedInstanceStateRestore()

        assertFalse(writer.uiState.value.active)
        assertNull(kept())
    }

    private fun startWriting() {
        val navigation = BubbleNavigation({ _, _ -> }, {}) {}
        val model = model(sharedReview())
        model.onAction(BubbleAction.Write("Still writing"))
        compose.setContent {
            NovelRealmTheme {
                BubbleScreen(navigation, stack.routes.lastIndex, model) { host ->
                    val root = RootNavigation({}, target.value, onOpenTarget = { target.value = null },
                        socialLink = link.value, consumeLink = { link.value = null })

                    stack.ExternalNavigation(root, host, {}) { error(it) }

                    if (stack.top == PublicProfileRoute(2)) NrText(NrTextRole.Inherit, "Linked profile")
                }
            }
        }

        compose.onNodeWithText("Still writing").assertIsDisplayed()
    }

    @Test
    fun aLinkedProfileCoversTheEditorUntilBackReturnsToItsDraft() {
        startWriting()

        link.value = "novelrealm://members/2"
        compose.onNodeWithText("Linked profile").assertIsDisplayed()
        compose.onNodeWithText("Still writing").assertDoesNotExist()

        stack.pop()
        compose.onNodeWithText("Still writing").assertIsDisplayed()
    }

    @Test
    fun aNewChapterAlertReachesUpdatesWithoutDiscardingThePost() {
        startWriting()

        target.value = PushTarget.of(AlertPlace.NewChapters)

        compose.onNodeWithText("Still writing").assertDoesNotExist()
        assertEquals(ShellPlace.NewChapters.name, stack.handleOf(0).get<String>(SHELL_PLACE))
        assertEquals("Still writing", kept()?.text)
    }
}
