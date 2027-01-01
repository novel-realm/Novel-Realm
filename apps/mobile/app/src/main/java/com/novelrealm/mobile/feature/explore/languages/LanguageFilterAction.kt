package com.novelrealm.mobile.feature.explore.languages

sealed interface LanguageFilterAction {

    data class ToggleLanguage(val language: String) : LanguageFilterAction

    data class ToggleSource(val sourceId: Long) : LanguageFilterAction
}
