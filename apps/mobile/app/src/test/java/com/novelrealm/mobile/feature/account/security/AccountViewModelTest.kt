package com.novelrealm.mobile.feature.account.security

import com.novelrealm.client.model.AuthProviderType
import com.novelrealm.client.model.ChangePasswordRequest
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.user
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.accountdata.AccountStores
import com.novelrealm.mobile.core.data.accountdata.ErasureNotes
import com.novelrealm.mobile.core.data.accountdata.LocalAccountData
import com.novelrealm.mobile.core.data.session.AccountKey
import com.novelrealm.mobile.core.data.session.SessionScoped
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.data.syncprofile.ProfileFiles
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException
import retrofit2.Response
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_FORBIDDEN

private const val CURRENT_PASSWORD = "ancien-secret"
private const val NEW_PASSWORD = "nouveau-secret"
private val ACCOUNT = user(id = 1, pseudo = "Lia", email = "lia@example.org")
private val FILLED_FORM = PasswordForm(CURRENT_PASSWORD, NEW_PASSWORD, NEW_PASSWORD)

private const val HTTP_TOO_MANY_REQUESTS = 429

class AccountViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private var account = ACCOUNT
    private var passwordFailure: Exception? = null
    private var deletionFailure: Exception? = null
    private var whileDeleting: () -> Unit = {}
    private val phone by lazy { ProfileFiles(folder.root) }
    private var lastPasswordChange: ChangePasswordRequest? = null

    private val profileApi = FakeProfileApi().apply {
        onMe = { account }
        onChangePassword = { body ->
            lastPasswordChange = body
            passwordFailure?.let { throw it }
        }

        onDeleteMe = {
            whileDeleting()
            deletionFailure?.let { throw it }
        }
    }

    private val sessionStore = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() }).apply {
        onAuthenticated(token = "jeton", pseudo = ACCOUNT.pseudo)
    }

    private fun createViewModel(): AccountViewModel {
        val data = LocalAccountData(ErasureNotes(InMemorySharedPreferences()), { phone },
            AccountStores(emptyList(), emptyList()), { ACCOUNT.id }, {}, mainDispatcherRule.dispatcher)

        return AccountViewModel(userRepository(profileApi = profileApi), sessionStore, data)
    }

    @Test
    fun theScreenKnowsThePseudoToTypeAndWhetherTheAccountHasAPassword() = runTest {
        account = ACCOUNT.copy(provider = AuthProviderType.GOOGLE)

        val state = createViewModel().uiState.value

        assertEquals("Lia", state.pseudo)
        assertTrue(state.isGoogleAccount)
        assertEquals(ACCOUNT.email, state.email)
    }

    @Test
    fun aSuccessfulChangeEmptiesTheFormAndTypingAgainClearsTheOutcome() = runTest {
        val viewModel = createViewModel()
        viewModel.onAction(AccountAction.EditPasswordForm(FILLED_FORM))

        viewModel.onAction(AccountAction.ChangePassword)

        val expected = ChangePasswordRequest(currentPassword = CURRENT_PASSWORD, newPassword = NEW_PASSWORD)
        assertEquals(expected, lastPasswordChange)
        assertTrue(viewModel.uiState.value.passwordChanged)
        assertEquals(PasswordForm(), viewModel.uiState.value.passwordForm)

        viewModel.onAction(AccountAction.EditPasswordForm(PasswordForm(currentPassword = "a")))
        assertFalse(viewModel.uiState.value.passwordChanged)
    }

    @Test
    fun aForbiddenAnswerMeansAWrongCurrentPasswordAndKeepsTheForm() = runTest {
        passwordFailure = httpError(HTTP_FORBIDDEN)

        val viewModel = createViewModel()
        viewModel.onAction(AccountAction.EditPasswordForm(FILLED_FORM))

        viewModel.onAction(AccountAction.ChangePassword)

        assertEquals(UiText.Resource(R.string.account_password_wrong_current_error),
            viewModel.uiState.value.passwordError)
        assertEquals(FILLED_FORM, viewModel.uiState.value.passwordForm)
        assertFalse(viewModel.uiState.value.isChangingPassword)
    }

    @Test
    fun tooManyWrongCurrentPasswordsAskToWait() = runTest {
        passwordFailure = httpError(HTTP_TOO_MANY_REQUESTS)

        val viewModel = createViewModel()
        viewModel.onAction(AccountAction.EditPasswordForm(FILLED_FORM))

        viewModel.onAction(AccountAction.ChangePassword)

        assertEquals(UiText.Resource(R.string.account_password_attempts_error), viewModel.uiState.value.passwordError)
        assertEquals(FILLED_FORM, viewModel.uiState.value.passwordForm)
    }

    @Test
    fun serverValidationAppearsUnderEachPasswordField() {
        val body = """{"code":"VALIDATION_FAILED","violations":[
            {"field":"currentPassword","code":"CURRENT_PASSWORD_REQUIRED","args":{},"message":"required"},
            {"field":"newPassword","code":"PASSWORD_TOO_SHORT","args":{"min":"12"},"message":"short"}]}"""
        passwordFailure = httpError(400, body)

        val viewModel = createViewModel()
        viewModel.onAction(AccountAction.EditPasswordForm(FILLED_FORM))
        viewModel.onAction(AccountAction.ChangePassword)

        val state = viewModel.uiState.value
        assertEquals(UiText.Resource(R.string.error_api_current_password_required), state.passwordError)
        assertEquals(UiText.Plural(R.plurals.error_api_password_too_short, 12), state.newPasswordError)
    }

    @Test
    fun aConflictWithoutMessageExplainsThatGoogleHoldsThePassword() = runTest {
        passwordFailure = httpError(HTTP_CONFLICT)

        val viewModel = createViewModel()
        viewModel.onAction(AccountAction.EditPasswordForm(FILLED_FORM))

        viewModel.onAction(AccountAction.ChangePassword)

        assertEquals(
            UiText.Resource(R.string.account_password_google_error),
            viewModel.uiState.value.passwordError,
        )
    }

    @Test
    fun deletingTheAccountEndsTheSession() = runTest {
        val viewModel = createViewModel()

        viewModel.onAction(AccountAction.DeleteAccount)

        assertTrue(viewModel.uiState.value.accountDeleted)
        assertFalse(sessionStore.isAuthenticated.value)
    }

    @Test
    fun aCallAnswered401DuringTheDeletionStillLetsTheDeviceForgetTheAccount() = runTest {
        val forgotten = mutableListOf<String>()

        sessionStore.register(object : SessionScoped {
            override fun onSessionEnded() = Unit

            override fun onAccountDeleted(account: AccountKey) {
                forgotten += account.name
            }
        })

        whileDeleting = { sessionStore.onUnauthorized() }

        createViewModel().onAction(AccountAction.DeleteAccount)

        assertEquals(listOf("pseudo-Lia"), forgotten)
    }

    @Test
    fun theDeletionKnowsWhetherAnotherAccountHasDataOnThePhone() = runTest {
        assertTrue(createViewModel().uiState.value.aloneOnPhone)

        File(folder.root, "reading-2.db").createNewFile()

        assertFalse(createViewModel().uiState.value.aloneOnPhone)
    }

    @Test
    fun aFailedDeletionSaysWhyAndKeepsTheSession() = runTest {
        deletionFailure = IOException("timeout")

        val viewModel = createViewModel()

        viewModel.onAction(AccountAction.DeleteAccount)

        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), viewModel.uiState.value.deleteError)
        assertFalse(viewModel.uiState.value.accountDeleted)
        assertTrue(sessionStore.isAuthenticated.value)
        assertNull(viewModel.uiState.value.passwordError)
    }
}

/** An error status with no message, neither in the body nor in the status line, as HTTP/2 answers carry none. */
private fun httpError(code: Int, body: String = ""): HttpException {
    val statusLine = okhttp3.Response.Builder()
        .code(code)
        .message("")
        .protocol(Protocol.HTTP_2)
        .request(Request.Builder().url("http://localhost/").build())
        .build()
    return HttpException(Response.error<Unit>(body.toResponseBody(null), statusLine))
}
