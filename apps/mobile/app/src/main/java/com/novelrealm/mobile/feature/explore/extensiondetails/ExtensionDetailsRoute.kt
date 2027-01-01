package com.novelrealm.mobile.feature.explore.extensiondetails

import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.data.source.extensions.ExtensionItem
import kotlinx.serialization.Serializable

/** The details of the extension the member added under [key], the key of its site file, as Mihon's. */
@Serializable
data class ExtensionDetailsRoute(val key: String) : NavKey

/** What the details of an extension open: the home page of its site in the WebView. */
data class ExtensionDetailsNavigation(
    val onBack: () -> Unit,
    val onOpenSite: (url: String, extension: ExtensionItem) -> Unit,
)
