package com.novelrealm.mobile.feature.settings.sync

import com.novelrealm.mobile.core.designsystem.text.UiText

/**
 * The sync at the top of the Settings: shown only while an account is signed in, when the last sync succeeded
 * ([lastSyncAt], null before the first), how many changes wait and what the server refused.
 */
internal data class SyncLineUiState(
    val visible: Boolean = false,
    val lastSyncAt: Long? = null,
    val pending: Long = 0,
    val refusals: List<SyncRefusalLine> = emptyList(),
    val failing: Boolean = false,
)

/** What the server refused and why; [novelId] is the novel a tap opens, null for what belongs to none. */
internal data class SyncRefusalLine(val title: UiText, val reason: UiText, val novelId: Long?)
