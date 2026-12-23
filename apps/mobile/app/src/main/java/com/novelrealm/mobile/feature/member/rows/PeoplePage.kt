package com.novelrealm.mobile.feature.member.rows

import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.connectivity.networkAvailable
import com.novelrealm.mobile.core.designsystem.frame.NrCompactMessage
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrMessageActionSpec
import com.novelrealm.mobile.core.designsystem.frame.NrMessageState
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.motion.rememberReducedMotion
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Curve
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isConnectionFailure
import com.novelrealm.mobile.core.ui.error.toUiText

/**
 * A list of people read page by page. [loaded] says the first page arrived; [appending] that a later page is on its
 * way under the rows already read, and [pageError] that it failed, while those rows stay.
 */
data class PeoplePage<T>(
    val rows: List<T> = emptyList(),
    val cursor: String? = null,
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: ApiResult.Error? = null,
    val pageError: Boolean = false,
    val appending: Boolean = false,
    private val droppedDuringLoad: Set<Long> = emptySet(),
) {
    /** The first page is on its way and nothing is shown yet: skeletons stand in for the rows. */
    val firstLoad: Boolean get() = rows.isEmpty() && error == null && (loading || !loaded)

    /** Why the rows shown could not be read again: they stay, and may be out of date. */
    val refreshError: ApiResult.Error? get() = error?.takeIf { rows.isNotEmpty() && !pageError }

    fun started(first: Boolean): PeoplePage<T> =
        copy(loading = true, appending = !first && rows.isNotEmpty(), error = null, pageError = false,
            droppedDuringLoad = emptySet())

    /** A page already in flight must not put a blocked member back. Later requests use the server's current policy. */
    fun without(memberId: Long, id: (T) -> Long): PeoplePage<T> =
        copy(rows = rows.filterNot { id(it) == memberId },
            droppedDuringLoad = if (loading) droppedDuringLoad + memberId else emptySet())

    fun arrived(items: List<T>, next: String?, first: Boolean, id: (T) -> Long): PeoplePage<T> {
        val all = if (first) items else rows + items

        val visible = if (droppedDuringLoad.isEmpty()) all else all.filterNot { id(it) in droppedDuringLoad }

        return copy(rows = visible.distinctBy(id), cursor = next, loading = false, appending = false, loaded = true,
            error = null, droppedDuringLoad = emptySet())
    }

    fun failed(failure: ApiResult.Error, first: Boolean): PeoplePage<T> =
        copy(loading = false, appending = false, error = failure, pageError = !first && rows.isNotEmpty())

    /** Without its rows when they are not [ofThisSearch], once that search failed: they would pass for its results. */
    fun kept(ofThisSearch: Boolean): PeoplePage<T> = if (ofThisSearch) this else copy(rows = emptyList(), cursor = null)
}

/** The centred state of a list that failed to load, in the style of its empty state. */
@Composable
internal fun PeopleFailure(error: ApiResult.Error, title: String, retry: () -> Unit, modifier: Modifier = Modifier) {
    val offline = error.isConnectionFailure && !networkAvailable()
    val action = NrMessageActionSpec(stringResource(R.string.common_retry), retry)

    if (offline) NrCompactMessage(NrMessage(stringResource(R.string.common_offline_title), "", action), modifier)
    else NrMessageState(NrMessage(title, error.toUiText().resolve(), action), Icons.Outlined.Refresh, modifier)
}

/** The banner over the rows a list keeps when it could not read them again, and nothing otherwise. */
@Composable
internal fun PeoplePage<*>.refreshFeedback(retry: () -> Unit): NrScreenFeedback {
    val reason = refreshError?.toUiText()?.resolve() ?: return NrScreenFeedback.Ready
    val message = NrMessage(reason, "", NrMessageActionSpec(stringResource(R.string.common_retry), retry))

    return NrScreenFeedback(NrPhase.Error(message, hasContent = true))
}

/** The end of [page] in a list: a spinner while its next page loads, the reason and “Retry” when it failed. */
internal fun LazyListScope.nextPageItem(page: PeoplePage<*>, key: String, retry: () -> Unit) {
    val error = page.error

    when {
        page.appending -> item(key = key) { NrLoadingFooter() }
        page.pageError && error != null -> item(key = key) { NrPageError(error.toUiText().resolve(), retry) }
    }
}

/** A row leaving a list fades out while the rows below close up, as a dismissed suggestion or an answered request. */
@Composable
internal fun Modifier.rowMotion(item: LazyItemScope): Modifier = if (rememberReducedMotion()) this else with(item) {
    this@rowMotion.animateItem(fadeInSpec = null, placementSpec = tween(Duration.enter, easing = Curve.standard),
        fadeOutSpec = tween(Duration.exit))
}
