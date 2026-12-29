package com.novelrealm.mobile.core.ui.activity

import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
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
import com.novelrealm.mobile.core.designsystem.social.heartInk
import com.novelrealm.mobile.core.designsystem.social.legible
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.tonal.contrastOf
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class, qualifiers = "fr-w320dp")
class PostActionsTest {
    @get:Rule val compose = createComposeRule()

    private val events = ArticleEvents({}, {}, {}, {}, {}, send = {}, share = {})
    private val focused = mutableStateOf(true)
    private val window = object : WindowInfo {
        override val isWindowFocused get() = focused.value
    }

    @Test
    fun everyFixedPaletteHasALegibleHeartAndCount() {
        for (theme in ThemePalette.entries) {
            for (dark in listOf(false, true)) {
                val owner = NrAppearance(dark, NrMotion.Full, PaletteOptions(theme))

                assertTrue("Heart on $theme dark=$dark", owner.legible(owner.heartInk()))
            }
        }
    }

    @Test
    fun anEmptyHeartAnnouncesZeroAndHasNoListAction() {
        val label = RuntimeEnvironment.getApplication().getString(R.string.ui_post_like_description)
        val post = socialPost(1).copy(reacted = false, reactionCount = 0)
        val actions = events.copy(onShowLikes = { _, _ -> error("Unexpected list") })

        compose.setContent { NovelRealmTheme { PostActionRow(post, null, actions) } }

        val heart = compose.onNodeWithContentDescription(label).assertContentDescriptionEquals(label, "0")
        assertFalse(heart.fetchSemanticsNode().config.contains(SemanticsActions.OnLongClick))
        compose.onNode(hasText("0"), useUnmergedTree = true).assertDoesNotExist()
    }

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
    fun holdingACountedHeartShowsItsReadersWithoutChangingTheVote() {
        val context = RuntimeEnvironment.getApplication()
        val shown = mutableListOf<Pair<Long, Long>>()
        val heart = showLikedPost { id, count -> shown += id to count }

        val hold = heart.fetchSemanticsNode().config[SemanticsActions.OnLongClick]
        assertEquals(context.getString(R.string.ui_show_likes_description), hold.label)
        heart.performTouchInput { longClick() }
        heart.assertIsOn()
        assertEquals(listOf(1L to 1234L), shown)
    }

    @Test
    fun closingTheListOfReadersLeavesNoHighlightUnderAFinger() {
        val heart = showLikedPost { _, _ -> focused.value = false }

        heart.performTouchInput { longClick() }
        focused.value = true
        heart.assertIsNotFocused()
    }

    @Test
    fun closingTheListOfReadersReturnsTheScreenReaderToTheHeart() {
        val manager = RuntimeEnvironment.getApplication().getSystemService(AccessibilityManager::class.java)

        shadowOf(manager).setTouchExplorationEnabled(true)

        val heart = showLikedPost { _, _ -> focused.value = false }

        heart.performTouchInput { longClick() }
        focused.value = true
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        heart.assertIsFocused()
    }

    private fun showLikedPost(onShowLikes: (Long, Long) -> Unit): SemanticsNodeInteraction {
        val post = socialPost(1).copy(reacted = true, reactionCount = 1234)
        val actions = events.copy(react = { error("Unexpected tap") }, onShowLikes = onShowLikes)

        compose.setContent {
            CompositionLocalProvider(LocalWindowInfo provides window) {
                NovelRealmTheme { PostActionRow(post, null, actions) }
            }
        }

        val label = RuntimeEnvironment.getApplication().getString(R.string.ui_post_unlike_description)

        return compose.onNodeWithContentDescription(label).assertContentDescriptionEquals(label, "1234")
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
