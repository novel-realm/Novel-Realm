package com.novelrealm.mobile.core.ui.activity

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.designsystem.colorscheme.system.PaletteOptions
import com.novelrealm.mobile.core.designsystem.colorscheme.system.ThemePalette
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.tonal.contrastOf
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class, qualifiers = "fr-w320dp")
class PostActionsTest {
    @get:Rule val compose = createComposeRule()

    private val events = ArticleEvents({}, {}, {}, {}, {}, send = {}, share = {})

    @Test
    fun aLikedCountHasTextContrastOnTheNordFeed() {
        assertCountContrast(NrAppearance(true, NrMotion.Full, PaletteOptions(ThemePalette.NORD)), liked = true)
    }

    @Test
    fun anUnlikedCountHasTextContrastOnTheLightTokyoNightFeed() {
        assertCountContrast(NrAppearance(false, NrMotion.Full, PaletteOptions(ThemePalette.TOKYONIGHT)), liked = false)
    }

    private fun assertCountContrast(appearance: NrAppearance, liked: Boolean) {
        val post = socialPost(1).copy(reacted = liked, reactionCount = 57)

        compose.setContent { NovelRealmTheme(appearance) { PostActionRow(post, null, events) } }

        val count = compose.onNode(hasText("57"), useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        count.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)

        val ink = layouts.single().layoutInput.style.color
        val ratio = contrastOf(ink.toArgb(), appearance.colors.canvas.toArgb())

        assertTrue("Count contrast was $ratio", ratio >= 4.5)
    }

    @Test
    fun theHeartAnnouncesItsStateBeforeAndAfterAReaction() {
        val context = RuntimeEnvironment.getApplication()
        val post = mutableStateOf(socialPost(1).copy(reacted = false))
        val actions = events.copy(react = { post.value = post.value.copy(reacted = true) })

        compose.setContent { NovelRealmTheme { PostActionRow(post.value, null, actions) } }

        compose.onNodeWithContentDescription(context.getString(R.string.ui_post_like_description))
            .assertIsOff().performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.ui_post_unlike_description)).assertIsOn()
    }

    @Test
    fun aSingleLineCountStaysCenteredInItsTouchTarget() {
        val context = RuntimeEnvironment.getApplication()
        val post = socialPost(1).copy(reacted = true, reactionCount = 57)

        compose.setContent { NovelRealmTheme { PostActionRow(post, null, events) } }

        val label = context.getString(R.string.ui_post_unlike_description)
        val button = compose.onNodeWithContentDescription(label).fetchSemanticsNode()
        val count = compose.onNode(hasText("57"), useUnmergedTree = true).fetchSemanticsNode()

        assertEquals(button.boundsInRoot.center.y, count.boundsInRoot.center.y, 1f)
    }

    @Test
    fun bothMillionCountsFitOnASmallPhoneAtDoubleTextSize() {
        val post = socialPost(1).copy(replyCount = 1_200_000, reactionCount = 1_200_000)

        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                NovelRealmTheme {
                    Box(Modifier.width(320.dp).padding(horizontal = NrSpace.lg)) { PostActionRow(post, null, events) }
                }
            }
        }

        val counts = compose.onAllNodes(hasText("M", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
        val layouts = mutableListOf<TextLayoutResult>()
        counts.forEach { it.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) }

        assertEquals(2, layouts.size)
        assertTrue(layouts.all { it.size.width >= it.multiParagraph.maxIntrinsicWidth.toInt() })
    }
}
