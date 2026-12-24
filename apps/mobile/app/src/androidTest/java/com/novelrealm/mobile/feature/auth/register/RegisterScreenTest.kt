package com.novelrealm.mobile.feature.auth.register

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.autofill.FillableData
import androidx.compose.ui.autofill.createFromText
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val EMAIL = "lectrice+lecture@example.test"
private const val PASSWORD = "mot de passe"

class RegisterScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun nextSkipsTheVisibilityControlAndSendUsesTheNewCredentials() {
        val actions = mutableListOf<RegisterAction>()
        show { actions += it }

        val pseudo = compose.onNodeWithText(text(R.string.auth_username_label))
        pseudo.performClick().performTextInput("Lectrice")
        pseudo.performImeAction()

        val email = compose.onNodeWithText(text(R.string.auth_email_label))
        email.assertIsFocused().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentType))
        email.performSemanticsAction(SemanticsActions.OnFillData) {
            it(requireNotNull(FillableData.createFromText(EMAIL)))
        }

        email.performImeAction()

        val password = compose.onNodeWithText(text(R.string.auth_password_minimum_label))
        password.assertIsFocused()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentType, ContentType.NewPassword))
        password.performSemanticsAction(SemanticsActions.OnFillData) {
            it(requireNotNull(FillableData.createFromText(PASSWORD)))
        }

        compose.onNodeWithContentDescription("Afficher le mot de passe").performClick()
        compose.onNodeWithContentDescription("Masquer le mot de passe").performClick()
        password.performImeAction()

        val sent = actions.filterIsInstance<RegisterAction.Submit>()
        assertEquals(listOf(RegisterAction.Submit("Lectrice", EMAIL, PASSWORD)), sent)
    }

    @Test
    fun theFormOpensWithTheKeyboardWhichMovesNoFieldAsItCloses() {
        var keyboardOpen = false
        show(onKeyboard = { keyboardOpen = it })
        compose.waitUntil(timeoutMillis = 5_000) { keyboardOpen }

        val fields = listOf(R.string.auth_username_label, R.string.auth_email_label,
            R.string.auth_password_minimum_label)
        val places = { fields.map { compose.onNodeWithText(text(it)).fetchSemanticsNode().positionInRoot } }
        val open = places()

        Espresso.closeSoftKeyboard()
        compose.waitUntil(timeoutMillis = 5_000) { !keyboardOpen }
        compose.waitForIdle()

        assertEquals(open, places())
    }

    @Test
    fun largeTypeKeepsTheActionReachableWithTheKeyboardOpen() {
        show(largeType = true)

        val password = compose.onNodeWithText(text(R.string.auth_password_minimum_label))
        password.performScrollTo().performClick().performTextInput(PASSWORD)

        compose.onNode(hasText(text(R.string.auth_create_account_label)) and hasClickAction()).assertIsDisplayed()
        password.assertIsFocused()
        compose.waitUntil {
            val field = password.fetchSemanticsNode()
            field.boundsInRoot.height >= field.size.height
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    private fun show(largeType: Boolean = false, onKeyboard: (open: Boolean) -> Unit = {},
        onAction: (RegisterAction) -> Unit = {}) {
        compose.setContent {
            val keyboardOpen = WindowInsets.isImeVisible
            SideEffect { onKeyboard(keyboardOpen) }

            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, if (largeType) 2f else 1f)) {
                NovelRealmTheme {
                    NrScreen(NrFrame.Detail()) { insets ->
                        RegisterContent(RegisterUiState(), onAction, Modifier.padding(insets))
                    }
                }
            }
        }
    }
}

private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
