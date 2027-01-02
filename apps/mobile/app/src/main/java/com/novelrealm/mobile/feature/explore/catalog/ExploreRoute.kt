package com.novelrealm.mobile.feature.explore.catalog

import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.data.source.extensions.ExtensionItem
import com.novelrealm.mobile.core.ui.notification.NotificationBellSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.Serializable

@Serializable
data object ExploreRoute : NavKey

/**
 * Where Explorer leads: the browse of a source, the global search, the language filter of the Sources tab or of the
 * Extensions tab, the repositories of the extensions, the site of an extension and the details of an added one, and the
 * novels of a source of the library to migrate. In the shell, its bar shows the shell's [bell]. [extensions] is true
 * while a notification asks for the Extensions tab, and [onExtensions] answers it once shown.
 */
data class ExploreNavigation(
    val onOpenSource: (sourceId: Long, latest: Boolean) -> Unit,
    val onGlobalSearch: () -> Unit,
    val onLanguages: (sources: Boolean) -> Unit,
    val onOpenSite: (url: String, extension: ExtensionItem) -> Unit,
    val onMigrateSource: (siteKey: String) -> Unit = {},
    val onExtensionDetails: (key: String) -> Unit = {},
    val onRepositories: () -> Unit = {},
    val scrollToTop: Flow<Unit> = emptyFlow(),
    val bell: () -> NotificationBellSpec? = { null },
    val extensions: Boolean = false,
    val onExtensions: () -> Unit = {},
)
