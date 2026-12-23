package com.novelrealm.mobile.feature.profile.comments

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.client.model.MemberCommentKind
import com.novelrealm.client.model.MemberCommentResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.catalog.chapterRefResponse
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.feature.profile.pager.ProfileTabEdges
import com.novelrealm.mobile.feature.profile.paging.ProfilePage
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
class ProfileCommentsTabTest {
    @get:Rule val screen = ScreenshotRule()
    private val comment = MemberCommentResponse(
        blockIndex = null, body = null, chapterId = 10, chapterNumber = 10, chapterTitle = "",
        createdAt = "2026-12-05T12:00:00Z", edited = false, gifPreviewUrl = null, gifUrl = null, id = 5,
        kind = MemberCommentKind.CHAPTER, likes = 0, mentions = emptyList(), novelCoverUrl = null, novelId = 1,
        novelTitle = "Roman", passageExcerpt = null, reply = false, replyCount = 0, spoiler = false,
        spoilerHidden = true, textHash = null, prevHash = null, nextHash = null, chapterRef = null, novelRef = null)

    @Test
    fun aCommentThatCouldNotBeRevealedSaysWhyUnderItsVeilWhichStillAsks() {
        val compose = screen.compose
        val page = ProfilePage(listOf(comment), loading = false)
        val state = mutableStateOf(ProfileCommentsUiState(page = page))
        val actions = mutableListOf<ProfileCommentsAction>()
        val reason = compose.activity.getString(R.string.error_network_unreachable_message)

        screen.show { ProfileCommentsTab(state.value, { actions += it }, ProfileTabEdges()) }
        compose.onNodeWithText(reason).assertDoesNotExist()

        compose.runOnIdle {
            state.value = state.value.copy(page = page.copy(
                revealErrors = mapOf(comment.rowId to ApiResult.Error(null, "offline"))))
        }

        compose.onNodeWithText(reason, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.kit_spoiler_reveal_label)).performClick()

        assertEquals(listOf<ProfileCommentsAction>(ProfileCommentsAction.Reveal(comment)), actions)
    }

    @Test
    fun aVeiledCommentOnAChapterItsSiteDoesNotNumberSaysOnlyThatItIsUnread() {
        val interlude = comment.copy(chapterNumber = 4,
            chapterRef = chapterRefResponse(comment.chapterId, ordinal = 4, title = "").copy(number = null))
        val open = interlude.copy(chapterTitle = "The gulls", body = "Words", spoilerHidden = false)

        assertEquals(UiText.Resource(R.string.ui_chapter_unread_label), interlude.chapterLine())
        assertEquals(UiText.Raw("The gulls"), open.chapterLine())
        assertEquals(UiText.Resource(R.string.common_chapter_number_short, listOf("10")), comment.chapterLine())
    }
}
