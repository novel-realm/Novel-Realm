package com.novelrealm.mobile.feature.explore.repositories

import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/** Mihon's extension stores: the repositories the extensions of the phone come from. */
@Serializable
data object RepositoriesRoute : NavKey

/** [offered] is the link that opened the app to add a repository, until the page has [heard] it. */
data class RepositoriesNavigation(val onBack: () -> Unit,
    val offered: StateFlow<String?> = MutableStateFlow(null), val heard: () -> Unit = {})
