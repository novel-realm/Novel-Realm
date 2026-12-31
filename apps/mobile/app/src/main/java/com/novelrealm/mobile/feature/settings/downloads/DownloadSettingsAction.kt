package com.novelrealm.mobile.feature.settings.downloads

/** The switches of the download settings. */
enum class DownloadSwitch {
    WIFI_ONLY, REMOVE_AFTER_MARKED_READ, REMOVE_BOOKMARKED, DOWNLOAD_NEW, DOWNLOAD_NEW_UNREAD_ONLY
}

/** The numbers the download settings pick. */
enum class DownloadNumber { PARALLEL_SOURCES, REMOVE_AFTER_READ_SLOTS, DOWNLOAD_AHEAD }

/** The sets of shelves the download settings name. */
enum class DownloadShelves { REMOVE_EXCLUDED, DOWNLOAD_NEW_INCLUDED, DOWNLOAD_NEW_EXCLUDED }

sealed interface DownloadSettingsAction {
    data class Toggle(val setting: DownloadSwitch, val on: Boolean) : DownloadSettingsAction
    data class Choose(val setting: DownloadNumber, val value: Int) : DownloadSettingsAction
    data class PickShelves(val setting: DownloadShelves, val keys: Set<String>) : DownloadSettingsAction
}
