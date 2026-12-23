package com.novelrealm.mobile.feature.auth.form

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.feature.auth.login.LoginAction
import com.novelrealm.mobile.feature.auth.login.LoginContent
import com.novelrealm.mobile.feature.auth.login.LoginUiState
import com.novelrealm.mobile.feature.auth.register.RegisterAction
import com.novelrealm.mobile.feature.auth.register.RegisterContent
import com.novelrealm.mobile.feature.auth.register.RegisterUiState
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val refusedEmail = mapOf(AuthField.Email to UiText.Resource(R.string.error_api_email_invalid))

/** A field the server refused, with no error for the form as a whole: its correction reaches the ViewModel. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class AuthFormEditTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun correctingARefusedAddressOfTheSignUpTellsIt() {
        val actions = mutableListOf<RegisterAction>()

        correctTheAddress { RegisterContent(RegisterUiState(fieldErrors = refusedEmail), { actions += it }) }

        assertEquals(listOf(RegisterAction.Edit(AuthField.Email)), actions.distinct())
    }

    @Test
    fun correctingARefusedAddressOfTheSignInTellsIt() {
        val actions = mutableListOf<LoginAction>()

        correctTheAddress { LoginContent(LoginUiState(fieldErrors = refusedEmail), { actions += it }) }

        assertEquals(listOf(LoginAction.Edit(AuthField.Email)), actions.distinct())
    }

    @Test
    fun theSignUpCanBeSentOnceEveryFieldIsFilled() {
        compose.setContent { NovelRealmTheme { RegisterContent(RegisterUiState(), {}) } }

        val send = hasText(text(AuthFormMode.Register.submitLabel)) and hasClickAction()

        listOf(AuthField.Email.label, AuthFormMode.Register.passwordLabel, AuthField.Pseudo.label).forEach { label ->
            compose.onNode(send).assertIsNotEnabled()
            compose.onNodeWithText(text(label)).performTextInput("a")
        }

        compose.onNode(send).assertIsEnabled()
    }

    private fun text(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)

    private fun correctTheAddress(form: @Composable () -> Unit) {
        compose.setContent { NovelRealmTheme { form() } }
        compose.onNodeWithText(text(AuthField.Email.label)).performTextInput("lectrice@example.com")
        compose.waitForIdle()
    }
}
