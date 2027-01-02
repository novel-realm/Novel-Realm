package com.novelrealm.mobile.feature.explore.sourcesettings

import com.novelrealm.mobile.core.data.source.setting.SourceSetting

/** The settings of a source under its [name], in the order and the words of its author. */
data class SourceSettingsUiState(
    val isLoading: Boolean = true,
    val name: String = "",
    val settings: List<SourceSetting> = emptyList(),
)
