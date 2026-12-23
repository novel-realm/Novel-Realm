package com.novelrealm.mobile.feature.reader.settings

import com.novelrealm.client.model.SpoilerMode
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.preference.reader.ReaderSettings

/**
 * [spoilers] is the account's setting of the spoiler gate, null until the server has told it, and [spoilerError] why
 * the server did not tell it, or refused the last choice.
 */
data class ReaderSettingsUiState(
    val preferences: ReaderSettings = ReaderSettings.DEFAULT, val resetId: Long? = null,
    val spoilers: SpoilerMode? = null,
    val spoilerError: ApiResult.Error? = null,
    val privateReading: Boolean = false,
) {
    val isDefault: Boolean
        get() = preferences == ReaderSettings.DEFAULT
}
