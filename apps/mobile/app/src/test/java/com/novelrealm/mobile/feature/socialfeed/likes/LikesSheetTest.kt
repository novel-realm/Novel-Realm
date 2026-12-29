package com.novelrealm.mobile.feature.socialfeed.likes

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.likes.liker
import com.novelrealm.mobile.core.designsystem.sheetmotion.rememberSheetExit
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.paging.NextPage
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class LikesSheetTest {
    @get:Rule val screen = ScreenshotRule()
    private val compose get() = screen.compose
    private val opened = mutableListOf<Long>()
    private val sent = mutableListOf<LikesAction>()
    private val everyone = LikesUiState(2, listOf(liker(1, "Mira").copy(mine = true), liker(2, "Kaito")), NextPage())
    private val shown = mutableStateOf(everyone)

    private fun show(state: LikesUiState) {
        shown.value = state
        screen.show { LikesSheet(shown.value, LikesSheetActions(opened::add, rememberSheetExit {}, sent::add)) }
    }

    @Test
    fun theReaderIsNamedAndMarkedAsThemselvesAndTheOthersHaveTheirNameAlone() {
        show(everyone)

        val you = compose.activity.getString(R.string.common_you)
        compose.onNodeWithText(compose.activity.getString(R.string.feed_likes_title, 2)).assertIsDisplayed()
        compose.onAllNodesWithText(you).assertCountEquals(1)
        compose.onNode(hasText("Mira") and hasText(you)).assertIsDisplayed()
        compose.onNodeWithText("Kaito").assertIsDisplayed()
    }

    @Test
    fun theMembersArriveWithoutMovingTheSheet() {
        show(LikesUiState(everyone.total))

        val title = compose.onNodeWithText(compose.activity.getString(R.string.feed_likes_title, everyone.total))
        val opening = title.getUnclippedBoundsInRoot()

        shown.value = everyone

        compose.onNodeWithText("Kaito").assertIsDisplayed()
        assertEquals(opening, title.getUnclippedBoundsInRoot())
    }

    @Test
    fun aTouchOpensAMemberButNotADeletedAccount() {
        show(everyone.copy(members = listOf(liker(2, "Kaito"), liker(3, "").copy(authorDeleted = true))))

        compose.onNodeWithText(compose.activity.getString(R.string.common_deleted_account_label)).performClick()
        compose.onNodeWithText("Kaito").performClick()

        assertEquals(listOf(2L), opened)
    }

    @Test
    fun reachingTheLastRowAsksForTheNextPage() {
        show(LikesUiState(60, (1L..40L).map { liker(it) }, NextPage("1")))
        assertEquals(emptyList<LikesAction>(), sent)

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Reader 40"))
        compose.waitForIdle()

        assertEquals(listOf(LikesAction.More), sent)
    }

    @Test
    fun aListThatCouldNotBeReadSaysItAndTriesAgain() {
        show(LikesUiState(4, next = NextPage("0").failed(UiText.Raw("offline"))))
        compose.onNodeWithText(compose.activity.getString(R.string.feed_likes_load_error_message)).assertIsDisplayed()

        compose.onNodeWithText(compose.activity.getString(R.string.common_retry)).performClick()

        assertEquals(listOf(LikesAction.Retry), sent)
    }

    @Test
    fun aListThatBecameEmptyWaitsForNothing() {
        show(LikesUiState(0, emptyList(), NextPage()))

        compose.onNodeWithText(compose.activity.getString(R.string.feed_likes_title, 0)).assertIsDisplayed()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.kit_loading_state))
            .assertDoesNotExist()
        compose.onNodeWithText(compose.activity.getString(R.string.common_retry)).assertDoesNotExist()
    }
}
