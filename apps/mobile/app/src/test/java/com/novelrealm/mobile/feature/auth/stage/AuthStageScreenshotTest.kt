package com.novelrealm.mobile.feature.auth.stage

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import com.novelrealm.mobile.core.designsystem.colorscheme.system.PaletteOptions
import com.novelrealm.mobile.core.designsystem.colorscheme.system.ThemePalette
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.feature.auth.form.AuthField
import com.novelrealm.mobile.feature.auth.form.credentialError
import com.novelrealm.mobile.feature.auth.login.LoginContent
import com.novelrealm.mobile.feature.auth.login.LoginUiState
import com.novelrealm.mobile.feature.auth.register.RegisterContent
import com.novelrealm.mobile.feature.auth.register.RegisterUiState
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val EMAIL = "mira@example.com"
private const val PASSWORD = "plume-et-encre"
private const val PSEUDO = "Mira"

// A spinner stands still outside full motion, so that the image of a pending sign-up does not depend on the frame.
private val light = NrAppearance(dark = false, motion = NrMotion.Reduced)
private val dark = light.copy(dark = true)
private val tidalWave = dark.copy(choice = PaletteOptions(ThemePalette.TIDAL_WAVE))

/** The page of the brand, the sign-in and the sign-up as the root shows them, in the frame of the app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class AuthStageScreenshotTest {
    @get:Rule val screenshots = ScreenshotRule()

    @Test
    fun theAppOpensOnTheBrandAndTheWayToEachForm() {
        screenshots.show(dark) { Room(AuthPage.Brand) { AuthBrandPage({}, it) } }

        screenshots.record("auth-brand-dark")
    }

    @Test
    fun theSignInAsksItsTwoFieldsUnderItsTitle() {
        screenshots.show(light) { Room(AuthPage.SignIn) { LoginContent(LoginUiState(), {}, it) } }

        screenshots.record("auth-login")
    }

    @Test
    fun aRefusedSignInSaysWhyUnderThePasswordInTheDark() {
        var state by mutableStateOf(LoginUiState())
        screenshots.show(dark) { Room(AuthPage.SignIn) { LoginContent(state, {}, it) } }

        type(AuthField.Email.label, EMAIL)
        type(AuthField.Password.label, PASSWORD)
        state = LoginUiState(error = com.novelrealm.mobile.core.designsystem.text.UiText.Resource(
            com.novelrealm.mobile.R.string.auth_email_or_password_error), errorField = AuthField.Password)
        screenshots.record("auth-login-error-dark")
    }

    @Test
    fun theSignUpAsksThePseudoFirstInAnotherTheme() {
        screenshots.show(tidalWave) { Room(AuthPage.SignUp) { RegisterContent(RegisterUiState(), {}, it) } }

        screenshots.record("auth-register-tidal-wave")
    }

    @Test
    fun aPendingSignUpKeepsItsActionInPlaceWhileItWaits() {
        var state by mutableStateOf(RegisterUiState())
        screenshots.show(light) { Room(AuthPage.SignUp) { RegisterContent(state, {}, it) } }

        type(AuthField.Email.label, EMAIL)
        type(com.novelrealm.mobile.R.string.auth_password_minimum_label, PASSWORD)
        type(AuthField.Pseudo.label, PSEUDO)
        state = RegisterUiState(isSubmitting = true)
        screenshots.record("auth-register-loading")
    }

    @Test
    fun aSignUpSentTooEarlySaysWhatEachFieldLacks() {
        val state = RegisterUiState(errorField = AuthField.Pseudo,
            fieldErrors = requireNotNull(credentialError("", "", pseudo = "")).fieldErrors)
        screenshots.show(dark) { Room(AuthPage.SignUp) { RegisterContent(state, {}, it) } }

        screenshots.record("auth-register-incomplete-dark")
    }

    private fun type(label: Int, text: String) {
        screenshots.compose.onNodeWithText(screenshots.compose.activity.getString(label)).performTextInput(text)
    }
}

@Composable
private fun Room(page: AuthPage, content: @Composable (Modifier) -> Unit) {
    NrScreen(NrFrame.Detail()) { padding ->
        AuthStage(page, Modifier.padding(padding)) { content(Modifier) }
    }
}
