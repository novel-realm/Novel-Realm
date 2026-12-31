package com.novelrealm.mobile.feature.reader.settings

import com.novelrealm.mobile.core.preference.reader.ReaderPreferences
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/** The display choices and the last reset made on this screen. A later choice takes priority over a delayed undo. */
internal class ReaderSettingsEditor(private val preferences: ReaderPreferences) {

    private var sequence = 0L
    private val previous = MutableStateFlow<Pair<Long, ReaderSettings>?>(null)

    val changes = combine(preferences.settingsChanges(), previous) { settings, entry ->
        settings to entry?.first?.takeIf { settings == ReaderSettings.DEFAULT }
    }

    fun update(transform: (ReaderSettings) -> ReaderSettings) {
        previous.value = null
        preferences.update(transform)
    }

    fun reset() {
        val settings = preferences.settings()

        if (settings == ReaderSettings.DEFAULT) return

        previous.value = ++sequence to settings
        preferences.set(ReaderSettings.DEFAULT)
    }

    fun resolve(id: Long, undo: Boolean) {
        val entry = previous.value ?: return

        if (entry.first != id) return

        previous.value = null

        if (undo && preferences.settings() == ReaderSettings.DEFAULT) preferences.set(entry.second)
    }
}
