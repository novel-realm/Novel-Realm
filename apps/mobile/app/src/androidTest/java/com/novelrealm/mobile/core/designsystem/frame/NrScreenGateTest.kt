package com.novelrealm.mobile.core.designsystem.frame

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NrScreenGateTest {
    private val resources get() = InstrumentationRegistry.getInstrumentation().targetContext.resources

    @get:Rule
    val compose = createComposeRule()

    /** Android keeps the keyboard mode a test asked for, and the tests that follow would no longer swipe a row. */
    @After
    fun returnToTouch() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    @Test
    fun aBusyButtonKeepsItsNameAndTheBookmarkExposesItsCheckedState() {
        lateinit var input: InputModeManager
        compose.setContent {
            input = LocalInputModeManager.current

            var busy by remember { mutableStateOf(false) }
            var marked by remember { mutableStateOf(false) }
            NovelRealmTheme {
                Column {
                    val state = if (busy) NrButtonStatus.Loading else NrButtonStatus.Ready
                    NrButton(NrButtonSpec(resources.getString(R.string.common_publish), state = state), { busy = true })
                    NrIconButton(NrIconButtonSpec("Signet", Icons.Outlined.Bookmark, checked = marked),
                        { marked = !marked })
                }
            }
        }

        compose.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        compose.onNodeWithText(resources.getString(R.string.common_publish)).performSemanticsAction(SemanticsActions.RequestFocus)
        compose.onNodeWithText(resources.getString(R.string.common_publish)).assertIsFocused().performClick()
        compose.onNodeWithText(resources.getString(R.string.common_publish)).assertIsNotEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, resources.getString(R.string.kit_button_busy_state)))
        compose.onNodeWithContentDescription("Signet").performClick().assertIsOn()
    }

    @Test
    fun offlineContentRemainsReadableAndUndoTargetsEachOperationOnce() {
        val performed = mutableListOf<String>()
        val pending = listOf(NrNotice("first", "Lecture retirée", resources.getString(R.string.common_undo)), NrNotice("second",
            "Lecture retirée", resources.getString(R.string.common_undo)))
        compose.setContent {
            val queue = NrNoticeQueue(pending) { id, result -> if (result == NrNoticeResult.Performed) performed += id }
            val offline = NrPhase.Offline(NrMessage(resources.getString(R.string.common_offline_title), "Données conservées"), hasContent = true)
            NovelRealmTheme {
                NrScreen(NrFrame.Detail(), NrScreenFeedback(phase = offline, notices = queue)) { padding ->
                    NrText(NrTextRole.Item, "Chapitre 12", Modifier.padding(padding))
                }
            }
        }

        // The strip of the app says the device is offline: a screen that has its content does not say it again
        compose.onNodeWithText(resources.getString(R.string.common_offline_title)).assertDoesNotExist()
        compose.onNodeWithText("Chapitre 12").assertExists()
        compose.onNodeWithText(resources.getString(R.string.common_undo)).performClick()
        compose.onNodeWithText(resources.getString(R.string.common_undo)).performClick()
        compose.onNodeWithText(resources.getString(R.string.common_undo)).assertDoesNotExist()
        assertEquals(listOf("first", "second"), performed)
    }
}
