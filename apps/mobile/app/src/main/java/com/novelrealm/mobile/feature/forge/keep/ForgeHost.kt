package com.novelrealm.mobile.feature.forge.keep

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** What the parts of the editor share: its state, the way to change it, and what they say to the member. */
internal class ForgeHost(
    val scope: CoroutineScope,
    val state: StateFlow<ForgeUiState>,
    val change: ((ForgeUiState) -> ForgeUiState) -> Unit,
) {
    private val undos = mutableMapOf<String, suspend () -> Unit>()
    private var said = 0

    fun say(message: UiText, undo: (suspend () -> Unit)? = null) {
        val id = "forge-${++said}"
        val notice = NrNotice(id, message, undo?.let { UiText.Resource(R.string.common_undo) })

        undo?.let { undos[id] = it }
        change { it.copy(notices = it.notices + notice) }
    }

    fun answered(id: String, result: NrNoticeResult) {
        val undo = undos.remove(id)

        change { state -> state.copy(notices = state.notices.filterNot { it.id == id }) }

        if (result == NrNoticeResult.Performed && undo != null) scope.launch { undo() }
    }
}
