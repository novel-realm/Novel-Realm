package com.novelrealm.mobile.core.ui.block

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmDialog
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmEvents
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmation
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve

/** The member someone is about to block; [busy] until the server answers, [error] when it refused. */
data class BlockPrompt(val memberId: Long, val pseudo: String, val busy: Boolean = false, val error: UiText? = null)

/** « Bloquer », asked alike wherever it starts: it stays open until the server agrees, or says why it refused. */
@Composable
fun BlockMemberDialog(prompt: BlockPrompt, confirm: () -> Unit, cancel: () -> Unit) {
    NrConfirmDialog(NrConfirmation(stringResource(R.string.common_block_confirm_title, prompt.pseudo),
        stringResource(R.string.common_block_consequences_message, prompt.pseudo),
        stringResource(R.string.common_block), destructive = true, busy = prompt.busy,
        error = prompt.error?.resolve()), NrConfirmEvents(confirm, cancel))
}
