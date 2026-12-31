package com.novelrealm.mobile.core.ui.comment.thread

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.novelrealm.client.model.MentionResponse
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
import kotlin.math.abs
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ThreadRepliesTest {
    @get:Rule val screen = ScreenshotRule()
    private val compose get() = screen.compose

    private val first = ThreadComment(id = 2, userId = 2, pseudo = "Kaito", avatarUrl = null, body = "I have a table")
    private val second = ThreadComment(id = 3, userId = 3, pseudo = "Nox", avatarUrl = null,
        body = "@Timeless Let us see it", mentions = listOf(MentionResponse("Timeless", "Timeless", 9)))
    private val root = ThreadComment(id = 1, userId = 1, pseudo = "Alice", avatarUrl = null, body = "I take notes",
        replies = listOf(first, second))

    private fun drawn(): PixelMap {
        val actions = CommentThreadActions(onReply = { _, _ -> }, onDelete = null, onOpenUser = {},
            feedback = ThreadFeedback.Hearts(onShowLikes = null), replyCounts = mapOf(root.id to root.replies.size))

        screen.show { CommentThread(root, actions) }

        return compose.onRoot().captureToImage().toPixelMap()
    }

    private fun node(text: String): SemanticsNode = compose.onNodeWithText(text).fetchSemanticsNode()

    private fun PixelMap.contrast(x: Int, y: Int): Float {
        val page = this[width - 1, height - 1]

        return this[x, y].distance(page)
    }

    private fun Color.distance(other: Color) = abs(red - other.red) + abs(green - other.green) + abs(blue - other.blue)

    @Test
    fun theLineOfAThreadKeepsOneColourWhereItsPiecesMeet() {
        val pixels = drawn()

        with(compose.density) {
            val x = (node(root.body).boundsInRoot.left - 30.dp.toPx()).roundToInt()
            val from = node(root.body).boundsInRoot.bottom.roundToInt()
            val to = node(second.body).boundsInRoot.top.roundToInt()
            val line = (from..to).map { pixels.contrast(x, it) }

            assertEquals(line.first(), line.max(), 0.01f)
        }
    }

    @Test
    fun theArrowBetweenTwoNamesIsAsVisibleAsTheNameItPointsTo() {
        val pixels = drawn()
        val author = node("Nox").boundsInRoot
        val target = node("Timeless").boundsInRoot

        fun strongest(from: Float, to: Float) = (from.roundToInt()..to.roundToInt()).maxOf { x ->
            (target.top.roundToInt()..target.bottom.roundToInt()).maxOf { y -> pixels.contrast(x, y) }
        }

        assertEquals(strongest(target.left, target.right), strongest(author.right + 1f, target.left - 1f), 0.02f)
    }
}
