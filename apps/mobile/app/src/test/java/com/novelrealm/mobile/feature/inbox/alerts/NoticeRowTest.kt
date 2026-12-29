package com.novelrealm.mobile.feature.inbox.alerts

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class, qualifiers = "fr-w360dp")
class NoticeRowTest {
    @get:Rule val compose = createComposeRule()

    private val heart = inboxNotice("social-2", "POST_COMMENT_REACTION").copy(postId = 8, replyId = 29,
        excerpt = "Le tableau tient sur trois murs, maintenant.")

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theSentenceStaysWholeUnderTheLongestNamesAndTheLargestText() {
        val kaito = heart.copy(actorId = 2, actorPseudo = "KaitoLeGrandVoyageurDesMondes1")
        val nox = heart.copy(id = "social-1", actorId = 5, actorPseudo = "NoxLaGardienneDuTempleOublie12")

        show(NoticeGroup(listOf(kaito, nox)), fontScale = 2f)

        val sentence = compose.onNodeWithText("${kaito.actorPseudo} et ${nox.actorPseudo} ont aimé votre commentaire",
            useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        sentence.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)

        assertFalse(layouts.single().hasVisualOverflow)
    }

    @Test
    fun anUnreadHeartIsSpokenAsOneRowWithTheWordsItIsOn() {
        show(NoticeGroup(listOf(heart)))

        compose.onNode(hasText("Bob a aimé votre commentaire") and hasText(heart.excerpt.orEmpty()) and
            hasStateDescription(text(R.string.inbox_notice_unread_state))).assertIsDisplayed()
    }

    @Test
    fun theFaceOfOnePersonIsNamedAndOpensTheirProfile() {
        val opened = mutableListOf<Long>()

        show(NoticeGroup(listOf(heart)), NoticeEvents({}, {}, openMember = { opened += it }))

        compose.onNodeWithContentDescription(text(R.string.ui_comment_member_profile_description, "Bob"))
            .performClick()
        compose.runOnIdle { assertEquals(listOfNotNull(heart.actorId), opened) }
    }

    private fun show(group: NoticeGroup, events: NoticeEvents = NoticeEvents({}, {}), fontScale: Float = 1f) =
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                NovelRealmTheme { NoticeRow(NoticeRowSpec(group), events, Modifier.width(360.dp)) }
            }
        }

    private fun text(id: Int, vararg values: Any) = RuntimeEnvironment.getApplication().getString(id, *values)
}
