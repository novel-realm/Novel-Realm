package com.novelrealm.mobile.core.ui.activity

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.client.model.PostShape
import com.novelrealm.client.model.PostVeilResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.postcaption.postVeil
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ActivityArticleTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun aWithheldReviewKeepsItsRatingOnTheBookUntilTheReviewIsRemoved() {
        val book = PostBookResponse(novelId = 1, title = "Dracula", coverImageUrl = null, chapterId = null,
            chapterNumber = null, chapterTitle = null, author = "Bram Stoker", chapterRef = null, novelRef = null)
        val post = socialPost(1).copy(book = book, kind = SocialPostKind.REVIEW, content = null, spoilerHidden = true,
            veil = PostVeilResponse(colour = null, ratio = null, reviewId = 24, shape = PostShape.TEXT, rating = 4))
        val shown = mutableStateOf(post)
        val label = RuntimeEnvironment.getApplication().resources.getQuantityString(R.plurals.ui_rating_stars_count,
            4, 4, 5)

        compose.setContent { NovelRealmTheme { PostBookCard(shown.value, shown.value.postVeil(false), {}) } }

        compose.onNodeWithContentDescription(label).assertIsDisplayed()

        shown.value = post.copy(attachmentDeleted = true)
        compose.onNodeWithText(book.title).assertIsDisplayed()
        compose.onNodeWithContentDescription(label).assertDoesNotExist()
    }

    @Test
    fun aMarkedPostKeepsTheNumberAndOpensTheNovelWithoutExposingTheChapterTitle() {
        val context = RuntimeEnvironment.getApplication()
        val book = PostBookResponse(novelId = 1, title = "Dracula", coverImageUrl = null, chapterId = 3,
            chapterNumber = 3, chapterTitle = "The castle", author = "Bram Stoker", chapterRef = null, novelRef = null)
        val post = socialPost(1).copy(book = book, spoiler = true)
        val revealed = mutableStateOf(false)
        val opened = mutableListOf<String>()

        compose.setContent {
            NovelRealmTheme { PostBookCard(post, post.postVeil(revealed.value), { opened += book.title }) }
        }

        compose.onNodeWithText(context.getString(R.string.common_chapter_number, "3")).assertIsDisplayed()
        compose.onNodeWithText("The castle", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Dracula").performClick()
        compose.runOnIdle { assertEquals(listOf("Dracula"), opened) }

        revealed.value = true

        compose.onNodeWithText("The castle", substring = true).assertIsDisplayed()
    }
}
