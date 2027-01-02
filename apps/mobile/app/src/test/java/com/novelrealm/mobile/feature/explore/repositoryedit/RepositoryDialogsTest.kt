package com.novelrealm.mobile.feature.explore.repositoryedit

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val THERE = "https://example.org/there.json"
private const val NEW = "https://example.org/new.json"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class RepositoryDialogsTest {
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val added = mutableListOf<String>()
    private var dismissals = 0
    private var entry by mutableStateOf(RepositoryEntry(listOf(THERE), null, adding = false, refused = null))

    private val add get() = compose.onNodeWithText(context.getString(R.string.explore_extension_add_label))

    private fun refusal(attempt: Int) =
        RefusedLink(NEW, UiText.Resource(R.string.explore_repository_no_answer_error), attempt)

    private fun open() = compose.setContent {
        NovelRealmTheme { RepositoryAddDialog(entry, { dismissals++ }) { added += it } }
    }

    @Test
    fun aRepositoryAlreadyThereCannotBeAddedTwice() {
        open()
        compose.onNode(hasSetTextAction()).performTextReplacement(" $THERE ")

        compose.onNodeWithText(context.getString(R.string.explore_repository_taken_error)).assertExists()
        add.assertIsNotEnabled()
    }

    @Test
    fun aRepositoryThatJustJoinedTheOthersIsNotCalledAlreadyThere() {
        entry = entry.copy(offered = NEW, adding = true)
        open()
        entry = entry.copy(links = listOf(THERE, NEW))

        compose.onNodeWithText(NEW).assertExists()
        compose.onNodeWithText(context.getString(R.string.explore_repository_taken_error)).assertDoesNotExist()
    }

    @Test
    fun aLinkThatFailsTwiceTheSameWayCanStillBeTriedAgain() {
        open()
        compose.onNode(hasSetTextAction()).performTextReplacement(NEW)

        repeat(2) { attempt ->
            add.performClick()
            entry = entry.copy(refused = refusal(attempt + 1))
            compose.onNodeWithText(context.getString(R.string.explore_repository_no_answer_error)).assertExists()
            add.assertIsEnabled()
        }

        assertEquals(listOf(NEW, NEW), added)
    }

    @Test
    fun theReasonOfARefusalLeavesOnceAnotherLinkIsTyped() {
        entry = entry.copy(refused = refusal(attempt = 1))
        open()

        val reason = compose.onNodeWithText(context.getString(R.string.explore_repository_no_answer_error))

        compose.onNode(hasSetTextAction()).performTextReplacement(NEW)
        reason.assertExists()
        compose.onNode(hasSetTextAction()).performTextReplacement("$NEW.gz")
        reason.assertDoesNotExist()
    }

    @Test
    fun aLinkThatIsSlowToAnswerCanBeGivenUp() {
        entry = entry.copy(adding = true)
        open()

        compose.onNodeWithText(context.getString(R.string.common_cancel)).performClick()

        assertEquals(1, dismissals)
    }
}
