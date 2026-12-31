package com.novelrealm.mobile.feature.settings.advanced

import com.novelrealm.mobile.core.sitenetwork.dns.DohProvider

internal sealed interface AdvancedSettingsAction {
    data object RefreshCovers : AdvancedSettingsAction

    data object ClearCookies : AdvancedSettingsAction

    data object ClearWebViewData : AdvancedSettingsAction

    data class ChooseDoh(val provider: DohProvider?) : AdvancedSettingsAction

    data class EditUserAgent(val userAgent: String) : AdvancedSettingsAction

    data object ResetUserAgent : AdvancedSettingsAction

    data class SetVerboseLogging(val on: Boolean) : AdvancedSettingsAction

    data class NoticeShown(val id: String) : AdvancedSettingsAction
}
