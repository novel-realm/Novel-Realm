package com.novelrealm.mobile.core.ui.comment.list

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeleton
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.discussion.DiscussionError
import com.novelrealm.mobile.core.designsystem.spacing.NrSize

private const val EMPTY_AREA = 0.7f
internal val EmptyDiscussionHeight = NrSize.expandedBar * 2

@Composable
internal fun DiscussionPlaceholder(
    rows: DiscussionRows,
    modifier: Modifier = Modifier,
    errorModifier: Modifier = Modifier,
) {
    val state = rows.state

    when {
        state.isLoading -> NrSkeleton(NrSkeletonPattern.Row)
        state.error != null -> DiscussionError(state.error.resolve(), errorModifier, onRetry = {
            rows.send(DiscussionAction.Retry)
        })
        else -> EmptyScreen(stringResource(R.string.reader_comment_empty), modifier)
    }
}

@Composable
internal fun LazyItemScope.placeholderHeight(headed: LazyListState?): Modifier {
    if (headed == null) return Modifier.fillParentMaxHeight(EMPTY_AREA)

    val density = LocalDensity.current
    val space by remember(headed, density) {
        derivedStateOf { with(density) { headed.layoutInfo.spaceUnderHeading().toDp() } }
    }

    return Modifier.height(maxOf(space, EmptyDiscussionHeight))
}

/** What the article and the heading leave of the screen: an empty discussion says so in its middle. */
private fun LazyListLayoutInfo.spaceUnderHeading(): Int {
    val above = visibleItemsInfo.filter { it.key == "header" || it.key == "heading" }

    return if (above.size < 2) 0 else (viewportSize.height - above.sumOf { it.size }).coerceAtLeast(0)
}
