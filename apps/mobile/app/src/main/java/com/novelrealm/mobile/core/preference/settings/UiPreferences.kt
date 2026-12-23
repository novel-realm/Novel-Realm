// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/domain/ui/UiPreferences.kt.
// Modified for Novel Realm: the theme keeps the app's accent and ids, which the account already stores, under the
// names of the synced preferences; the date format is the app's own; no relative time, time format, tablet mode or
// images in descriptions.
package com.novelrealm.mobile.core.preference.settings

import com.novelrealm.mobile.core.data.preferences.AccentId
import com.novelrealm.mobile.core.data.preferences.AppTheme
import com.novelrealm.mobile.core.data.preferences.AppThemeChoice
import com.novelrealm.mobile.core.data.preferences.ThemeMode
import com.novelrealm.mobile.core.preference.store.Preference
import com.novelrealm.mobile.core.preference.store.PreferenceStore
import com.novelrealm.mobile.core.preference.store.getEnum
import com.novelrealm.mobile.core.preference.synced.SyncedPreferenceKey
import com.novelrealm.mobile.core.ui.date.CalendarDateFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** What the root theme of the app draws with. */
data class AppAppearance(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: AccentId = AccentId.DEFAULT,
    val themeChoice: AppThemeChoice = AppThemeChoice(),
)

/** The theme of the app and the format of its dates. */
class UiPreferences(preferenceStore: PreferenceStore) {

    val themeMode: Preference<ThemeMode> = preferenceStore.getObjectFromString(
        SyncedPreferenceKey.THEME_MODE.key, ThemeMode.SYSTEM, ThemeMode::id, ThemeMode::fromId,
    )

    val accent: Preference<AccentId> = preferenceStore.getObjectFromString(
        SyncedPreferenceKey.ACCENT.key, AccentId.DEFAULT, AccentId::id, AccentId::fromId,
    )

    val appTheme: Preference<AppTheme> = preferenceStore.getObjectFromString(
        SyncedPreferenceKey.APP_THEME.key, AppTheme.DEFAULT, AppTheme::id, { AppTheme.named(it) ?: AppTheme.DEFAULT },
    )

    val themeDarkAmoled: Preference<Boolean> = preferenceStore.getBoolean(SyncedPreferenceKey.PURE_BLACK.key, false)

    val dateFormat: Preference<CalendarDateFormat> =
        preferenceStore.getEnum(CalendarDateFormat.KEY, CalendarDateFormat.SYSTEM)

    fun appearance(): AppAppearance =
        AppAppearance(themeMode.get(), accent.get(), AppThemeChoice(appTheme.get(), themeDarkAmoled.get()))

    /**
     * [appearance] now, then at each change of one of its preferences: read together, so that another account's theme
     * comes whole.
     */
    fun appearanceChanges(): Flow<AppAppearance> =
        combine(themeMode.changes(), accent.changes(), appTheme.changes(), themeDarkAmoled.changes()) {
            _, _, _, _ -> appearance()
        }.distinctUntilChanged()
}
