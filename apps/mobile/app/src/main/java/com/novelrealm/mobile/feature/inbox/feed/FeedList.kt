package com.novelrealm.mobile.feature.inbox.feed

// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyContent
import com.novelrealm.mobile.core.designsystem.placeholder.LoadingScreen
import com.novelrealm.mobile.core.designsystem.row.ListGroupHeader
import com.novelrealm.mobile.core.designsystem.scroll.StayAtTopEffect
import com.novelrealm.mobile.core.designsystem.scroll.VerticalFastScroller
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.ContentAlpha
import com.novelrealm.mobile.core.ui.date.LocalDay
import com.novelrealm.mobile.core.ui.date.rememberLocalDay
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect

internal data class FeedPage<T>(
    val items: List<T>,
    val loading: Boolean,
    val error: UiText?,
    val offline: Boolean,
    val loadingMore: Boolean,
    val hasMore: Boolean,
    val pageError: UiText?,
) {
    val failure: UiText? get() = if (error != null && offline) UiText.Resource(R.string.inbox_feed_offline_label)
    else error

    val idle: Boolean get() = !loading && !loadingMore
    private val failed: Boolean get() = error != null || pageError != null
    val canLoadMore: Boolean get() = hasMore && idle && !failed
}

/** How a feed reads its rows; [emptyIcon] stands above the [empty] message. */
internal data class FeedSpec<T>(
    val key: (T) -> String,
    val dateOf: (T) -> String,
    val empty: String,
    val retry: () -> Unit,
    val more: () -> Unit,
    val emptyIcon: ImageVector? = null,
)

@Composable
internal fun <T> FeedList(page: FeedPage<T>, spec: FeedSpec<T>,
    day: LocalDay = rememberLocalDay(), row: @Composable (T) -> Unit) {
    val list = rememberLazyListState()

    if (page.items.isEmpty()) {
        EmptyFeed(page, spec)

        return
    }

    StayAtTopEffect(list, spec.key(page.items.first()))

    val sections = remember(page.items, spec.dateOf, day) { feedSections(page.items, spec.dateOf, day) }

    if (page.canLoadMore) {
        LoadMoreEffect(list, spec.more)
    }

    VerticalFastScroller(list, Modifier.fillMaxSize()) {
        LazyColumn(state = list) {
            page.failure?.let { item { FeedMessage(it, spec.retry) } }

            sectionItems(sections, spec, row)
            footerItems(page, spec)
        }
    }
}

private fun <T> LazyListScope.sectionItems(sections: Map<FeedSection, List<T>>, spec: FeedSpec<T>,
    row: @Composable (T) -> Unit) {
    sections.forEach { (section, items) ->
        if (sections.size > 1) item(key = "section-${section.name}") {
            ListGroupHeader(stringResource(section.label))
        }

        items(items, key = spec.key) { item -> row(item) }
    }
}

private fun <T> LazyListScope.footerItems(page: FeedPage<T>, spec: FeedSpec<T>) {
    if (page.pageError != null) item(key = "more-error") { NrPageError(page.pageError.resolve(), spec.more) }

    if (page.loadingMore) item(key = "more") { NrLoadingFooter() }
}

@Composable
private fun <T> EmptyFeed(page: FeedPage<T>, spec: FeedSpec<T>, modifier: Modifier = Modifier) {
    val failure = page.failure

    if (page.canLoadMore) SideEffect(page) { spec.more() }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            failure != null -> FeedMessage(failure, spec.retry)
            page.pageError != null -> FeedMessage(page.pageError, spec.more)
            page.loading || page.loadingMore || page.canLoadMore ->
                LoadingScreen()
            else -> EmptyFeedMessage(spec)
        }
    }
}

@Composable
private fun <T> EmptyFeedMessage(spec: FeedSpec<T>) {
    val icon = spec.emptyIcon
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = ContentAlpha.SECONDARY)

    EmptyContent(spec.empty, Modifier.fillMaxSize(), decoration = icon?.let {
        { NrIcon(NrIconSpec(it, null), Modifier.size(NrSize.touch), tint = muted) }
    })
}

@Composable
private fun FeedMessage(text: UiText, retry: () -> Unit) {
    val message = text.resolve()
    Column(Modifier.fillMaxWidth().padding(NrSpace.lg), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
        NrText(NrTextRole.Body, message)
        NrButton(NrButtonSpec(stringResource(R.string.common_retry), NrButtonKind.Text), retry)
    }
}
