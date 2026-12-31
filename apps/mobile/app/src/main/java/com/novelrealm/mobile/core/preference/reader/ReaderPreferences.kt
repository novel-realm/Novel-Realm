// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Shaped after mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/reader/setting/ReaderPreferences.kt.
// Modified for Novel Realm: the settings of a text reader rather than of a page viewer, under the names of the synced
// preferences, and read or written all at once as a ReaderSettings for the sheet that tunes them together.
package com.novelrealm.mobile.core.preference.reader

import com.novelrealm.mobile.core.preference.store.Preference
import com.novelrealm.mobile.core.preference.store.PreferenceStore
import com.novelrealm.mobile.core.preference.synced.SyncedPreferenceKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** The reader settings follow the member between devices except for the local volume controls. */
class ReaderPreferences(private val preferenceStore: PreferenceStore) {

    private val defaults = ReaderSettings.DEFAULT

    val fontSize: Preference<Int> = preferenceStore.getInt(SyncedPreferenceKey.READER_FONT_SIZE.key, defaults.fontSize)

    val lineHeight: Preference<Float> =
        preferenceStore.getFloat(SyncedPreferenceKey.READER_LINE_HEIGHT.key, defaults.lineHeight)

    val paragraphGap: Preference<Float> =
        preferenceStore.getFloat(SyncedPreferenceKey.READER_PARAGRAPH_GAP.key, defaults.paragraphGap)

    val font: Preference<ReaderFont> = preferenceStore.getObjectFromString(
        SyncedPreferenceKey.READER_FONT.key, defaults.font, ReaderFont::id, ReaderFont::fromId,
    )

    val justify: Preference<Boolean> =
        preferenceStore.getBoolean(SyncedPreferenceKey.READER_JUSTIFY.key, defaults.justify)

    val theme: Preference<ReaderTheme> = preferenceStore.getObjectFromString(
        SyncedPreferenceKey.READER_THEME.key, defaults.theme, ReaderTheme::id, ReaderTheme::fromId,
    )

    val keepScreenOn: Preference<Boolean> =
        preferenceStore.getBoolean(SyncedPreferenceKey.READER_KEEP_SCREEN_ON.key, defaults.keepScreenOn)

    val fullscreen: Preference<Boolean> =
        preferenceStore.getBoolean(SyncedPreferenceKey.READER_FULLSCREEN.key, defaults.fullscreen)

    private val volumeKeys = preferenceStore.getBoolean("reader_volume_keys", defaults.volumeKeys)
    private val volumeKeysInverted =
        preferenceStore.getBoolean("reader_volume_keys_inverted", defaults.volumeKeysInverted)

    val margin: Preference<Int> = preferenceStore.getInt(SyncedPreferenceKey.READER_MARGIN.key, defaults.margin)

    val inTextComments: Preference<Boolean> =
        preferenceStore.getBoolean(SyncedPreferenceKey.IN_TEXT_COMMENTS.key, defaults.inTextComments)

    val inTextReactions: Preference<Boolean> =
        preferenceStore.getBoolean(SyncedPreferenceKey.IN_TEXT_REACTIONS.key, defaults.inTextReactions)

    val inTextQuotes: Preference<Boolean> =
        preferenceStore.getBoolean(SyncedPreferenceKey.IN_TEXT_QUOTES.key, defaults.inTextQuotes)

    private val all: List<Preference<*>> = listOf(fontSize, lineHeight, paragraphGap, font, justify, theme,
        keepScreenOn, fullscreen, volumeKeys, volumeKeysInverted, margin, inTextComments, inTextReactions, inTextQuotes)

    /** Every setting now, each held within its range whatever another device wrote. */
    fun settings(): ReaderSettings = ReaderSettings(
        fontSize = fontSize.get().coerceIn(ReaderSettings.FONT_SIZE_RANGE.toIntRange()),
        lineHeight = lineHeight.get().coerceIn(ReaderSettings.LINE_HEIGHT_RANGE),
        paragraphGap = paragraphGap.get().coerceIn(ReaderSettings.PARAGRAPH_GAP_RANGE),
        font = font.get(),
        justify = justify.get(),
        theme = theme.get(),
        keepScreenOn = keepScreenOn.get(),
        fullscreen = fullscreen.get(),
        volumeKeys = volumeKeys.get(),
        volumeKeysInverted = volumeKeysInverted.get(),
        margin = margin.get().coerceIn(ReaderSettings.MARGIN_RANGE.toIntRange()),
        inTextComments = inTextComments.get(),
        inTextReactions = inTextReactions.get(),
        inTextQuotes = inTextQuotes.get(),
    )

    /** [settings] now, then at each change of one of them. */
    fun settingsChanges(): Flow<ReaderSettings> =
        combine(all.map { it.changes() }) { settings() }.distinctUntilChanged()

    /**
     * Writes the settings of [value] that differ from the ones held, and only those: a setting the member did not
     * touch keeps its stamp, so another device's change to it is not overwritten.
     */
    fun set(value: ReaderSettings) = preferenceStore.editor.edit {
        fontSize.setIfChanged(value.fontSize)
        lineHeight.setIfChanged(value.lineHeight)
        paragraphGap.setIfChanged(value.paragraphGap)
        font.setIfChanged(value.font)
        justify.setIfChanged(value.justify)
        theme.setIfChanged(value.theme)
        keepScreenOn.setIfChanged(value.keepScreenOn)
        fullscreen.setIfChanged(value.fullscreen)
        volumeKeys.setIfChanged(value.volumeKeys)
        volumeKeysInverted.setIfChanged(value.volumeKeysInverted)
        margin.setIfChanged(value.margin)
        inTextComments.setIfChanged(value.inTextComments)
        inTextReactions.setIfChanged(value.inTextReactions)
        inTextQuotes.setIfChanged(value.inTextQuotes)
    }

    fun update(transform: (ReaderSettings) -> ReaderSettings) = set(transform(settings()))
}

private fun <T> Preference<T>.setIfChanged(value: T) {
    if (get() != value) set(value)
}

private fun ClosedFloatingPointRange<Float>.toIntRange(): IntRange = start.toInt()..endInclusive.toInt()
