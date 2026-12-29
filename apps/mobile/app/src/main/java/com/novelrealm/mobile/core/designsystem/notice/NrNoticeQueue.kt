package com.novelrealm.mobile.core.designsystem.notice

import com.novelrealm.mobile.core.designsystem.text.UiText

/** A message of the snackbar. One that [endsWithScreen] is over once its screen is left, as if its time had run out. */
data class NrNotice(val id: String, val message: UiText, val actionLabel: UiText? = null,
    val withDismissAction: Boolean = false, val indefinite: Boolean = false, val endsWithScreen: Boolean = false,
    val timeoutMillis: Long? = null) {
    constructor(id: String, message: String, actionLabel: String? = null) :
        this(id, UiText.Raw(message), actionLabel?.let(UiText::Raw))
}

enum class NrNoticeResult { Performed, Dismissed }

data class NrNoticeQueue(val pending: List<NrNotice>, val onResult: (String, NrNoticeResult) -> Unit) {
    internal fun next(completed: Collection<String>): NrNotice? = pending.firstOrNull { it.id !in completed }
}
