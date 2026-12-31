package com.novelrealm.mobile.feature.settings.more

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object MoreRoute : NavKey

data class MoreNavigation(val onBack: () -> Unit, val onOpen: (Page) -> Unit) {
    enum class Page { Queue, Categories, Storage, Settings, About }
}
