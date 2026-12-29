package com.novelrealm.mobile.feature.reader.style

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.preference.reader.ReaderSettings

@Composable
internal fun discussionSwitches(prefs: ReaderSettings, update: ReaderSettingsUpdate): List<Preference.Switch> = listOf(
    Preference.Switch(stringResource(R.string.reader_settings_inline_comments_label), prefs.inTextComments,
        { value -> update { it.copy(inTextComments = value) } }),
    Preference.Switch(stringResource(R.string.reader_settings_paragraph_reactions_label), prefs.inTextReactions,
        { value -> update { it.copy(inTextReactions = value) } }),
    Preference.Switch(stringResource(R.string.reader_settings_inline_quotes_label), prefs.inTextQuotes,
        { value -> update { it.copy(inTextQuotes = value) } }),
)
