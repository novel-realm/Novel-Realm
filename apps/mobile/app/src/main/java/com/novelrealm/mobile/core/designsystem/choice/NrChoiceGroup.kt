package com.novelrealm.mobile.core.designsystem.choice

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontFamily

@Immutable
data class NrChoice<T>(val id: T, val label: String, val count: Long? = null, val enabled: Boolean = true,
    val fontFamily: FontFamily? = null)

/** The [options] of a choice and the one [selected]. The list never changes in place: another one replaces it. */
@Immutable
data class NrChoiceGroup<T>(val options: List<NrChoice<T>>, val selected: T)
