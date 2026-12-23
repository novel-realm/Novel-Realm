package com.novelrealm.mobile.feature.inbox.alerts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NoticeRowAccessibilityTest {
    @get:Rule
    val compose = createComposeRule()

    private val notice = SocialNoticeResponse(postId = null, conversationId = null, id = "social-12", seq = 12L, kind = "FOLLOW_REQUEST",
        read = false, createdAt = "2026-12-05T08:00:00Z", actorId = 9L, actorPseudo = "Camille", eventCount = 1,
        actorAvatarUrl = null, novelId = null, novelTitle = null, chapterId = null, chapterNumber = null,
        commentKind = null, commentId = null, blockIndex = null, excerpt = null, chapterRef = null,
        novelRef = null, replyId = null, messageId = null)
    private fun unread() = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
        text(R.string.inbox_notice_unread_state))

    @Test
    fun theUnreadStateAndTheOpenActionBelongToOneFullSizeTarget() {
        // A request has its two answers in the row, whose touch targets reach the middle of it
        val follower = notice.copy(kind = "NEW_FOLLOWER")
        var opens = 0
        compose.setContent {
            NovelRealmTheme(motion = NrMotion.Instant) {
                NoticeRow(NoticeRowSpec(NoticeGroup(listOf(follower))), NoticeEvents({ opens++ }, {}))
            }
        }

        compose.onNode(unread()).assertHasClickAction().assertHeightIsAtLeast(NrSize.touch).performClick()
        compose.runOnIdle { assertEquals(1, opens) }
    }

    @Test
    fun theSpokenReadActionWorksWithoutASwipeAndClearsTheUnreadState() {
        compose.setContent {
            var read by remember { mutableStateOf(false) }
            NovelRealmTheme(motion = NrMotion.Instant) {
                NoticeRow(NoticeRowSpec(NoticeGroup(listOf(notice.copy(read = read)))),
                    NoticeEvents({}, { read = true }))
            }
        }

        val actions = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))
            .fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle { assertTrue(actions.single { it.label == text(R.string.inbox_notice_mark_read_label) }.action()) }

        compose.onNode(unread()).assertDoesNotExist()
    }

    @Test
    fun aRequestIsAnsweredInPlaceWithoutOpeningTheRow() {
        val answers = mutableListOf<Boolean>()
        var opens = 0
        compose.setContent {
            NovelRealmTheme(motion = NrMotion.Instant) {
                NoticeRow(NoticeRowSpec(NoticeGroup(listOf(notice))), NoticeEvents({ opens++ }, {},
                    answer = { answers += it }))
            }
        }

        compose.onNodeWithText(text(R.string.common_accept)).performClick()
        compose.onNodeWithText(text(R.string.common_decline)).performClick()
        compose.runOnIdle {
            assertEquals(listOf(true, false), answers)
            assertEquals(0, opens)
        }
    }

    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
}
