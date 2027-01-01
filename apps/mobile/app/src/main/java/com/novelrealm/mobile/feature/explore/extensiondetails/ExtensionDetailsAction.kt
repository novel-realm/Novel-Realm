package com.novelrealm.mobile.feature.explore.extensiondetails

sealed interface ExtensionDetailsAction {

    /** Mihon's « Uninstall »: the extension is removed at once, and the screen closes. */
    data object Remove : ExtensionDetailsAction

    data class ToggleSource(val sourceId: Long) : ExtensionDetailsAction

    /** Mihon's « Enable all » and « Disable all ». */
    data class SetAllSources(val enabled: Boolean) : ExtensionDetailsAction

    data object ClearCookies : ExtensionDetailsAction
}
