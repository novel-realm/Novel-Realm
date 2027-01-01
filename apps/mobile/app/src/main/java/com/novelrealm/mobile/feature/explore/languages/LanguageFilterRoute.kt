package com.novelrealm.mobile.feature.explore.languages

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * The languages Explorer shows, as Mihon's two filter screens: with [sources], those of the added sources and, under
 * each enabled language, its sources to hide; otherwise the languages of the index and the repositories.
 */
@Serializable
data class LanguageFilterRoute(val sources: Boolean) : NavKey

data class LanguageFilterNavigation(val onBack: () -> Unit, val onRepositories: () -> Unit = {})
