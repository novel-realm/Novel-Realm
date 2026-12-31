package com.novelrealm.mobile.feature.settings.downloads

/** A shelf the settings may name: its [key] as the settings keep it, and its [name]; the default shelf has none. */
data class ShelfOption(val key: String, val name: String?)

data class DownloadSettingsUiState(
    val switches: Map<DownloadSwitch, Boolean> = emptyMap(),
    val numbers: Map<DownloadNumber, Int> = emptyMap(),
    val shelves: Map<DownloadShelves, Set<String>> = emptyMap(),
    val shelfOptions: List<ShelfOption> = emptyList(),
) {
    fun isOn(setting: DownloadSwitch): Boolean = switches[setting] == true

    fun valueOf(setting: DownloadNumber): Int = numbers[setting] ?: 0

    fun keysOf(setting: DownloadShelves): Set<String> = shelves[setting].orEmpty()
}
