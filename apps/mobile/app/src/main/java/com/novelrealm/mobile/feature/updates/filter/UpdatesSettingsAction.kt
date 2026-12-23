package com.novelrealm.mobile.feature.updates.filter

sealed interface UpdatesSettingsAction {
    data class Toggle(val filter: UpdatesFilterKind) : UpdatesSettingsAction
    data class CycleCategory(val key: String) : UpdatesSettingsAction
}
