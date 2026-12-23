package com.novelrealm.mobile.feature.settings.hub

import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.ui.opening.Opening
import com.novelrealm.mobile.core.ui.opening.TracedRoute
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute : NavKey, TracedRoute {
    override val opening: Opening get() = Opening.Settings
}

/** [onOpen] opens a category on a phone; a tablet shows it beside the list instead. [onNovel] opens a refused novel. */
data class SettingsNavigation(val onBack: () -> Unit, val onOpen: (Page) -> Unit, val onSearch: () -> Unit,
    val onNovel: (Long) -> Unit) {
    /** The categories of the settings, in the order of Mihon's, with the account and the notifications of the app. */
    enum class Page { Appearance, Library, Reader, Downloads, Account, Notifications, Storage, Privacy, Advanced,
        About }
}
