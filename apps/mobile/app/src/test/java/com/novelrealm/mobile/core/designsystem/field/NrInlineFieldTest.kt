package com.novelrealm.mobile.core.designsystem.field

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NrInlineFieldTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun attachmentAndRecipientSearchExposeEachPromptOnlyOnce() {
        compose.setContent {
            NovelRealmTheme {
                Column {
                    NrPillSearchField("", {}, NrPillSearchSpec("Find a book", inSheet = true))
                    NrSearchField(TextFieldValue(), NrSearchEvents("Find a member", {}))
                }
            }
        }

        for (label in listOf("Find a book", "Find a member")) {
            compose.onNodeWithContentDescription(label).assertExists()
            compose.onNodeWithText(label).assertDoesNotExist()
        }
    }

    @Test
    fun aMessageReplacesOnlyTheSelectionAndLocksWhileSending() {
        val draft = mutableStateOf(TextFieldValue("Hello Ada"))
        val sending = mutableStateOf(false)

        compose.setContent {
            NovelRealmTheme {
                val spec = NrInlineFieldSpec("Write a message", NrInlineKind.Message(4, !sending.value))

                NrInlineField(draft.value, { draft.value = it }, spec, Modifier.testTag("draft"))
            }
        }

        val input = compose.onNodeWithTag("draft")

        compose.onNodeWithContentDescription("Write a message").assertExists()
        input.performClick().performTextInputSelection(TextRange(6, 9))
        input.performTextInput("Jo")
        input.assertTextEquals("Hello Jo")
        compose.onNodeWithContentDescription("Write a message").assertExists()
        compose.runOnIdle { sending.value = true }
        input.assertIsNotEnabled()

        assertEquals(TextRange(8), draft.value.selection)
    }

    @Test
    fun stretchingAPostKeepsTheKeyboardAndTheSelection() {
        val draft = mutableStateOf(TextFieldValue("Hello Ada"))
        val expanded = mutableStateOf(false)

        compose.setContent {
            NovelRealmTheme {
                val kind = NrInlineKind.Post(expanded.value, readOnly = false)

                NrInlineField(draft.value, { draft.value = it }, NrInlineFieldSpec("Write", kind),
                    Modifier.testTag("post"))
            }
        }

        val input = compose.onNodeWithTag("post")

        input.performClick().performTextInputSelection(TextRange(6, 9))
        compose.runOnIdle { expanded.value = true }
        input.assertIsFocused().performTextInput("Jo")
        compose.runOnIdle { expanded.value = false }
        input.assertIsFocused().assertTextEquals("Hello Jo")
        assertEquals(TextRange(8), draft.value.selection)
    }

    @Test
    fun searchSubmitsTheCurrentTextOnceAndClearingRestoresTheHint() {
        val query = mutableStateOf("")
        val submissions = mutableListOf<String>()
        val spec = NrInlineFieldSpec("Find a title", NrInlineKind.Search) { submissions.add(query.value) }

        compose.setContent {
            NovelRealmTheme {
                NrInlineField(query.value, { query.value = it }, spec, Modifier.testTag("query"))
            }
        }

        val input = compose.onNodeWithTag("query")

        input.performClick().performTextInput("Moon")
        input.assertTextEquals("Moon")
        input.performImeAction()
        compose.waitForIdle()

        assertEquals(listOf("Moon"), submissions)

        input.performTextClearance()
        compose.onNodeWithText("Find a title", useUnmergedTree = true).assertExists()
        compose.runOnIdle { assertEquals("", query.value) }
    }
}
