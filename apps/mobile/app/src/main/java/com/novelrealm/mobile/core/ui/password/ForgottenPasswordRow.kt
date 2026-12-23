package com.novelrealm.mobile.core.ui.password

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.row.NrListRow
import com.novelrealm.mobile.core.designsystem.row.NrRowSpec

/** The question of a member who lost their password, at the sign-in and on the password page: a tap answers it. */
@Composable
internal fun ForgottenPasswordRow(modifier: Modifier = Modifier) {
    var answered by rememberSaveable { mutableStateOf(false) }
    val answer = stringResource(R.string.account_password_reset_unavailable_message)

    NrListRow(NrRowSpec(stringResource(R.string.account_password_forgot_label),
        supporting = answer.takeIf { answered }, onClick = { answered = !answered }), modifier)
}
