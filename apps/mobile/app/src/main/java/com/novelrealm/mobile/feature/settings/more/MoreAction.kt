package com.novelrealm.mobile.feature.settings.more

internal sealed interface MoreAction {
    data class DownloadedOnly(val on: Boolean) : MoreAction
    data class PrivateReading(val on: Boolean) : MoreAction
}
