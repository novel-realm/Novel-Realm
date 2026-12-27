package com.novelrealm.mobile.app.root

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.app.shell.SHELL_PLACE
import com.novelrealm.mobile.app.shell.ShellPlace
import com.novelrealm.mobile.app.shell.ShellRoute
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
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleViewModelBaseTest
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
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

    private fun startWriting() {
        val navigation = BubbleNavigation({ _, _ -> null }, { _, _ -> }, {}) {}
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
