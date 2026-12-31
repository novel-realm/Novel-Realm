// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.account.security

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.connectivity.networkAvailable
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmEvents
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrMessageActionSpec
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.network.isConnectionFailure
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed
import com.novelrealm.mobile.core.ui.settings.PreferencePage
import com.novelrealm.mobile.core.ui.settings.PreferenceScaffold
import com.novelrealm.mobile.feature.account.deletion.AccountDeletion
import com.novelrealm.mobile.feature.account.deletion.DeleteAccountDialog
import com.novelrealm.mobile.feature.account.deletion.dangerZonePreferences
import com.novelrealm.mobile.feature.account.signout.SignOutAction
import com.novelrealm.mobile.feature.account.signout.SignOutDialog
import com.novelrealm.mobile.feature.account.signout.SignOutViewModel

@Composable
fun AccountScreen(navigation: AccountNavigation, modifier: Modifier = Modifier,
    viewModel: AccountViewModel = viewModel(factory = AccountViewModel.Factory),
    signOut: SignOutViewModel = viewModel(factory = SignOutViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val signOutState by signOut.uiState.collectAsStateWithLifecycle()
    var editingProfile by rememberSaveable { mutableStateOf(false) }
    ReloadEffect(returnsOnly = true) {
        if (editingProfile) {
            editingProfile = false
            viewModel.onAction(AccountAction.Refresh)
        }
    }

    MoveWhenResumed(state.accountDeleted) { navigation.onAccountDeleted() }
    MoveWhenResumed(signOutState.done) { navigation.onLogout() }

    AccountContent(state, { action ->
        when (action) {
            AccountAction.Logout -> signOut.onAction(SignOutAction.Start(removeData = false))
            AccountAction.LogoutAndRemove -> signOut.onAction(SignOutAction.Start(removeData = true))
            AccountAction.EditProfile -> {
                editingProfile = true
                navigation.onEditProfile()
            }
            else -> viewModel.onAction(action)
        }
    }, navigation.onBack, modifier)

    SignOutDialog(signOutState, signOut::onAction)
}

@Composable
internal fun accountSearchScreen(
    viewModel: AccountViewModel = viewModel(factory = AccountViewModel.Factory),
): List<Preference> {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    return accountPreferences(state, {}, AccountLinks({}, {}))
}

/** [onBack] is null beside the list of the settings on a tablet, which has no way back. */
@Composable
internal fun AccountContent(uiState: AccountUiState, onAction: (AccountAction) -> Unit, onBack: (() -> Unit)?,
    modifier: Modifier = Modifier) {
    var delete by rememberSaveable { mutableStateOf(false) }
    var password by rememberSaveable { mutableStateOf(false) }

    if (password) {
        val close = {
            if (!uiState.isChangingPassword) {
                onAction(AccountAction.EditPasswordForm(PasswordForm()))
                password = false
            }
        }

        BackHandler(onBack = close)
        PreferencePage(NrTopBarSpec(stringResource(R.string.account_password_title), close), modifier) { pad ->
            PasswordSection(uiState, { onAction(AccountAction.EditPasswordForm(it)) },
                { onAction(AccountAction.ChangePassword) }, Modifier.padding(pad))
        }

        SideEffect(uiState.passwordChanged) { if (uiState.passwordChanged) password = false }
    } else {
        val links = AccountLinks(onPassword = {
            onAction(AccountAction.DismissSuccess)
            password = true
        }, onDelete = { delete = true })

        PreferenceScaffold(NrTopBarSpec(stringResource(R.string.account_title), onBack),
            accountPreferences(uiState, onAction, links), modifier,
            uiState.feedback(!networkAvailable(), onAction))
    }

    if (delete && uiState.pseudo.isNotBlank()) {
        val deletion = AccountDeletion(uiState.pseudo, uiState.aloneOnPhone, uiState.isDeleting,
            uiState.deleteError?.resolve())

        DeleteAccountDialog(deletion, NrConfirmEvents(onConfirm = { onAction(AccountAction.DeleteAccount) },
            onCancel = {
                delete = false
                onAction(AccountAction.DismissDeleteError)
            }))
    }
}

/** The pages the account opens: the change of the password, and the deletion of the account. */
internal data class AccountLinks(val onPassword: () -> Unit, val onDelete: () -> Unit)

/**
 * The identity of the member and how they sign in, then the deletion of the account, once it is loaded. Signing out
 * needs no server: it shows as soon as the account loaded or failed to, so that a phone offline signs out too.
 */
@Composable
internal fun accountPreferences(state: AccountUiState, onAction: (AccountAction) -> Unit, links: AccountLinks):
    List<Preference> {
    val loaded = state.pseudo.isNotBlank()
    val google = state.isGoogleAccount

    return listOf(
        Preference.Group(stringResource(R.string.account_identity_title), listOf(
            Preference.Text(stringResource(R.string.profile_edit_title),
                PreferenceOptions(stringResource(R.string.account_edit_profile_summary)),
                onClick = { onAction(AccountAction.EditProfile) }),
            Preference.Text(stringResource(R.string.account_email_label), PreferenceOptions(state.email),
                visible = state.email != null),
        ), loaded),
        Preference.Group(stringResource(R.string.account_security_title), listOf(
            Preference.Text(stringResource(R.string.account_sign_in_label),
                PreferenceOptions(stringResource(R.string.account_google_label)), visible = google),
            Preference.Text(stringResource(R.string.account_change_password_label), PreferenceOptions(
                stringResource(R.string.account_password_changed_message).takeIf {
                state.passwordChanged }), visible = !google, onClick = links.onPassword),
        ), loaded),
        Preference.Group(stringResource(R.string.account_session_title), listOf(
            Preference.Text(stringResource(R.string.account_sign_out_label),
                onClick = { onAction(AccountAction.Logout) }),
            Preference.Text(stringResource(R.string.account_sign_out_remove_label),
                onClick = { onAction(AccountAction.LogoutAndRemove) }),
        ), loaded || state.loadError != null),
        dangerZonePreferences(links.onDelete).copy(visible = loaded),
    )
}

/**
 * A failure to reach the server while the device is [offline] is told by the app's strip, not as the account's; either
 * failure leaves the way to sign out on the screen.
 */
@Composable
private fun AccountUiState.feedback(offline: Boolean, action: (AccountAction) -> Unit): NrScreenFeedback {
    val error = loadError
    val phase = when {
        error != null -> {
            val unreached = error.isConnectionFailure && offline
            val titleId = if (unreached) R.string.account_offline_title else R.string.account_unavailable_title
            val title = stringResource(titleId)
            val message = NrMessage(title, error.accountMessage().resolve(),
                NrMessageActionSpec(stringResource(R.string.common_retry), { action(AccountAction.Refresh) }))
            if (unreached) NrPhase.Offline(message, hasContent = true) else NrPhase.Error(message, hasContent = true)
        }
        pseudo.isEmpty() -> NrPhase.Loading(NrSkeletonPattern.Row)
        else -> NrPhase.Content
    }

    return NrScreenFeedback(phase)
}
