package com.novelrealm.mobile.feature.auth.login

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.autofill.FillableData
import androidx.compose.ui.autofill.createFromText
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.auth.form.AuthField
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val EMAIL = "lectrice@example.com"
private const val PASSWORD = "motdepasse"
private val SUBMIT_LABEL get() = text(R.string.auth_login_label)
private val EXPIRED_NOTICE get() = text(R.string.error_session_expired_message)
private val EMAIL_LABEL get() = text(R.string.auth_email_label)

@RunWith(AndroidJUnit4::class)
class LoginScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theButtonSubmitsTheCredentialsOnceBothAreTyped() {
        val actions = mutableListOf<LoginAction>()
        showLoginContent(LoginUiState(), onAction = { actions += it })
        composeRule.onNodeWithText(SUBMIT_LABEL).assertIsNotEnabled()

        composeRule.onNodeWithText(EMAIL_LABEL).performTextInput(EMAIL)
        composeRule.onNodeWithText(text(R.string.auth_password_label)).performTextInput(PASSWORD)
        composeRule.onNodeWithText(SUBMIT_LABEL).assertIsEnabled().performClick()

        assertEquals(listOf(LoginAction.Submit(EMAIL, PASSWORD)), actions.filterIsInstance<LoginAction.Submit>())
    }

    @Test
    fun anExpiredSessionIsExplained() {
        showLoginContent(LoginUiState(sessionExpired = true))

        composeRule.onNodeWithText(EXPIRED_NOTICE).assertExists()
    }

    @Test
    fun anErrorReplacesTheExpiryNotice() {
        val message = text(R.string.auth_email_or_password_error)
        showLoginContent(LoginUiState(error = UiText.Resource(R.string.auth_email_or_password_error),
            sessionExpired = true, errorField = AuthField.Password))

        composeRule.onNodeWithText(text(R.string.auth_password_label))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, message))
        composeRule.onNodeWithText(EXPIRED_NOTICE).assertDoesNotExist()
    }

    @Test
    fun autofillAndPastingSubmitExactCredentialsFromTheKeyboard() {
        val actions = mutableListOf<LoginAction>()
        showLoginContent(LoginUiState(), onAction = { actions += it })

        val address = composeRule.onNodeWithText(EMAIL_LABEL)
        address.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentType))
        address.performClick().performSemanticsAction(SemanticsActions.OnFillData) {
            it(requireNotNull(FillableData.createFromText(EMAIL)))
        }

        address.performImeAction()

        val password = composeRule.onNodeWithText(text(R.string.auth_password_label))
        password.assertIsFocused()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentType, ContentType.Password))

        val clipboard = InstrumentationRegistry.getInstrumentation().targetContext
            .getSystemService(ClipboardManager::class.java)
        val pasted = " $PASSWORD! "
        val previous = composeRule.runOnIdle { clipboard.primaryClip }

        try {
            composeRule.runOnIdle {
                val clip = ClipData.newPlainText("Test", pasted)
                clip.description.extras = PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }

                clipboard.setPrimaryClip(clip)
            }

            password.performSemanticsAction(SemanticsActions.PasteText)
            password.performImeAction()
        } finally {
            composeRule.runOnIdle {
                if (previous == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) clipboard.clearPrimaryClip()
                else clipboard.setPrimaryClip(previous ?: ClipData.newPlainText("", ""))
            }
        }

        assertEquals(listOf(LoginAction.Submit(EMAIL, pasted)), actions.filterIsInstance<LoginAction.Submit>())
    }

    @Test
    fun theBusyActionRemainsVisibleAndAnnouncesItsState() {
        val actions = mutableListOf<LoginAction>()
        showLoginContent(LoginUiState(isSubmitting = true), onAction = { actions += it })

        val buttonRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        composeRule.onNode(hasText(SUBMIT_LABEL) and buttonRole).assertIsDisplayed().assertIsNotEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "En cours"))
            .performTouchInput { click() }
        composeRule.onNodeWithText("${text(R.string.auth_register_prompt)} ${text(R.string.auth_register_label)}")
            .assertIsNotEnabled()
            .performTouchInput { click() }

        composeRule.runOnIdle { assertEquals(emptyList<LoginAction>(), actions) }
    }

    private fun showLoginContent(uiState: LoginUiState, onAction: (LoginAction) -> Unit = {}) {
        composeRule.setContent {
            NovelRealmTheme {
                LoginContent(uiState = uiState, onAction = onAction)
            }
        }
    }
}

private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
