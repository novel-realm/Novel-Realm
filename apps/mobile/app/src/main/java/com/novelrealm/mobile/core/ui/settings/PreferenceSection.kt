package com.novelrealm.mobile.core.ui.settings

import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference

/** The rows a feature lends the settings screen of another, and what that screen says of their loading and saving. */
data class PreferenceSection(val rows: List<Preference> = emptyList(),
    val feedback: NrScreenFeedback = NrScreenFeedback.Ready)
