package com.novelrealm.mobile.feature.account.deletion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmDialog
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmEvents
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmation

internal fun confirmsDeletion(typed: String, pseudo: String): Boolean = pseudo.isNotBlank() && typed.trim() == pseudo

/** The deletion to confirm; [alone], the downloads and the sites go with the last account of the phone. */
internal data class AccountDeletion(val pseudo: String, val alone: Boolean, val isDeleting: Boolean,
    val error: String? = null)

@Composable
internal fun DeleteAccountDialog(deletion: AccountDeletion, events: NrConfirmEvents) {
    val pseudo = deletion.pseudo
    var input by rememberSaveable(pseudo, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val phone = stringResource(if (deletion.alone) R.string.account_delete_alone_details else
        R.string.account_delete_shared_details)

    NrConfirmDialog(NrConfirmation(stringResource(R.string.account_delete_confirm),
        "${stringResource(R.string.account_delete_warning_message)}\n\n$phone", stringResource(R.string.common_delete),
        destructive = true, requiredText = pseudo, input = input, busy = deletion.isDeleting, error = deletion.error),
        events.copy(onInput = { value ->
            input = if (confirmsDeletion(value.text, pseudo) && value.text != pseudo) {
                TextFieldValue(pseudo, TextRange(pseudo.length))
            } else value
        }))
}
