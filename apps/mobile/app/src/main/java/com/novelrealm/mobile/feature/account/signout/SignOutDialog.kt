package com.novelrealm.mobile.feature.account.signout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmDialog
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmEvents
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmation
import com.novelrealm.mobile.core.designsystem.dialog.NrDialog
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress

/**
 * The count of the changes a sign-out leaves on the phone: "37 changes not saved yet", then trying again or signing
 * out anyway; or, before removing this phone's data, how many would be lost and what goes with them. In between, the
 * wait for the server, which a member may leave until the sign-out itself began.
 */
@Composable
internal fun SignOutDialog(state: SignOutUiState, onAction: (SignOutAction) -> Unit, modifier: Modifier = Modifier) {
    val dismiss = { onAction(SignOutAction.Dismiss) }

    if (state.waiting) {
        NrDialog(stringResource(R.string.account_sign_out_waiting_title), dismiss.takeIf { state.flushing }, modifier) {
            NrProgress()
        }
    }

    if (!state.asking) return

    val count = state.pending.toInt()
    val prompt = if (state.removeData) {
        NrConfirmation(stringResource(R.string.account_sign_out_remove_title), removalMessage(count, state.alone),
            stringResource(R.string.account_sign_out_remove_confirm), destructive = true)
    } else {
        NrConfirmation(stringResource(R.string.account_sign_out_pending_title),
            pluralStringResource(R.plurals.account_sign_out_pending_message, count, count),
            stringResource(R.string.account_sign_out_anyway), cancelLabel = stringResource(R.string.common_retry))
    }

    val retry = { onAction(SignOutAction.Retry) }
    val cancel = if (state.removeData) dismiss else retry

    NrConfirmDialog(prompt, NrConfirmEvents({ onAction(SignOutAction.Confirm) }, cancel, onDismiss = dismiss),
        modifier)
}

/** What becomes of the library, then of the rest: the downloads and the sites stay for another account's sake. */
@Composable
@ReadOnlyComposable
private fun removalMessage(pending: Int, alone: Boolean): String {
    val library = if (pending > 0) {
        pluralStringResource(R.plurals.account_sign_out_remove_message, pending, pending)
    } else {
        stringResource(R.string.account_sign_out_remove_empty_message)
    }

    val rest = if (alone) R.string.account_sign_out_remove_alone_details else
        R.string.account_sign_out_remove_shared_details

    return "$library\n\n${stringResource(rest)}"
}
