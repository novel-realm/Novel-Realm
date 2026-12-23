package com.novelrealm.mobile.feature.profile.showcase

import com.novelrealm.client.model.ShowcaseNovelResponse
import com.novelrealm.mobile.core.data.link.LinkStanding
import com.novelrealm.mobile.core.network.ApiResult

internal const val MAX_SHOWCASE = 3

/**
 * The showcase being chosen: the novels already shown, then the library of the phone, by the server's id, or by the
 * phone's own id made negative while the server does not know the novel yet. [linking] is the novel picked that
 * waits for the server's id, and [unlinked] says the last one could not get it.
 */
data class ShowcaseUiState(
    val books: List<ShowcaseNovelResponse>? = null,
    val original: List<Long> = emptyList(),
    val selected: List<Long> = emptyList(),
    val error: ApiResult.Error? = null,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val linking: Long? = null,
    /** Why the novel picked last could not be shown, when the server did not name it. */
    val unlinked: LinkStanding? = null,
) {
    internal val hasChanges get() = books != null && selected != original

    /** Every place is taken: another novel only comes in by replacing one. */
    internal val full get() = selected.size >= MAX_SHOWCASE

    /** The chosen novels in their order, the order of the profile's shelf. */
    internal val chosen: List<ShowcaseNovelResponse>
        get() = selected.mapNotNull { id -> books.orEmpty().firstOrNull { it.id == id } }
}

sealed interface ShowcaseAction {
    data object Load : ShowcaseAction
    data class Toggle(val id: Long) : ShowcaseAction

    /** [incoming] takes the place of [outgoing], at the same rank. */
    data class Replace(val outgoing: Long, val incoming: Long) : ShowcaseAction
    data object Save : ShowcaseAction
}

/** The selection once [outgoing] gave its place to [incoming]; unchanged when either is not where it should be. */
internal fun List<Long>.replacing(outgoing: Long, incoming: Long): List<Long> =
    if (outgoing !in this || incoming in this) this else map { if (it == outgoing) incoming else it }
