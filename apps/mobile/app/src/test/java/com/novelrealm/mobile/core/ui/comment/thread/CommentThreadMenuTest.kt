package com.novelrealm.mobile.core.ui.comment.thread

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.novelrealm.mobile.R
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
class CommentThreadMenuTest {
    @get:Rule val screen = ScreenshotRule()
    private val compose get() = screen.compose
    private val opened = mutableListOf<Long>()
    private val comment = ThreadComment(id = 1, userId = 9, pseudo = "Alice", avatarUrl = null, body = "The first line")

    @Test
    fun aLongPressOnTheAuthorOpensTheMenuOfTheMessageAndATapTheProfile() {
        val copy = compose.activity.getString(R.string.ui_comment_copy_text_label)
        val actions = CommentThreadActions(onReply = { _, _ -> }, onDelete = null, onOpenUser = { opened += it })

        screen.show { CommentThread(comment, actions) }

        compose.onNodeWithText("Alice").performClick()
        assertEquals(listOf(9L), opened)

        compose.onNodeWithText("Alice").performTouchInput { longClick() }
        compose.onNodeWithText(copy).assertIsDisplayed()
        assertEquals(listOf(9L), opened)
    }

    @Test
    fun aLongPressOnTheAvatarOpensTheMenuOfTheMessage() {
        val copy = compose.activity.getString(R.string.ui_comment_copy_text_label)
        val avatar = compose.activity.getString(R.string.ui_comment_member_profile_description, "Alice")
        val actions = CommentThreadActions(onReply = { _, _ -> }, onDelete = null, onOpenUser = { opened += it })

        screen.show { CommentThread(comment, actions) }
        compose.onNodeWithContentDescription(avatar).performTouchInput { longClick() }

        compose.onNodeWithText(copy).assertIsDisplayed()
        assertEquals(emptyList<Long>(), opened)
    }
}
