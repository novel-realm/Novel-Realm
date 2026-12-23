package com.novelrealm.mobile.feature.updates.filter

import androidx.compose.runtime.Immutable
import com.novelrealm.mobile.core.preference.checkbox.TriStateFilter

/** The filters of Updates as the sheet shows them. */
@Immutable
data class UpdatesSettingsUiState(
    val downloaded: TriStateFilter = TriStateFilter.DISABLED,
    val unread: TriStateFilter = TriStateFilter.DISABLED,
    val started: TriStateFilter = TriStateFilter.DISABLED,
    val bookmarked: TriStateFilter = TriStateFilter.DISABLED,
    /** Null while the categories load. */
    val categories: List<UpdatesCategoryFilter>? = null,
)

/** A category of the library by its [key] in the settings, included in Updates or not; the default one has no name. */
@Immutable
data class UpdatesCategoryFilter(val key: String, val name: String, val state: TriStateFilter)

/** The filters of the sheet's first tab. */
enum class UpdatesFilterKind { Downloaded, Unread, Started, Bookmarked }
