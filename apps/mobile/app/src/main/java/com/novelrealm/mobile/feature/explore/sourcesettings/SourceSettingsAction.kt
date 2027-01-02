package com.novelrealm.mobile.feature.explore.sourcesettings

import com.novelrealm.mobile.core.data.source.setting.SourceSetting

sealed interface SourceSettingsAction {

    /** Keeps [setting] as the member left it, at once. */
    data class Change(val setting: SourceSetting) : SourceSettingsAction
}
