package com.novelrealm.mobile.core.ui.comment.reaction

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarSize
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyContent
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreenCommand
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

private const val LIST_SCREEN_FRACTION = 0.5f
private val ROW_HEIGHT = NrAvatarSize.row + NrSpace.sm * 2

/** [rows] is null until they are read. */
@Composable
internal fun <T : Any> ColumnScope.ReactorsContent(rows: T?, failure: String?, onRetry: () -> Unit,
    content: @Composable (T) -> Unit) {
    when {
        failure != null -> EmptyContent(
            failure,
            Modifier.fillMaxWidth().padding(vertical = NrSpace.section),
            listOf(EmptyScreenCommand(stringResource(R.string.common_retry), Icons.Rounded.Refresh, onRetry)),
        )

        rows == null -> NrProgress(Modifier.align(Alignment.CenterHorizontally).padding(NrSpace.section))
        else -> content(rows)
    }
}

@Composable
@ReadOnlyComposable
internal fun reactorListHeight(): Dp = with(LocalDensity.current) {
    (LocalWindowInfo.current.containerSize.height * LIST_SCREEN_FRACTION).toDp()
}

/** The room to keep for [count] members still to be read, so that their rows do not push the sheet up. */
@Composable
@ReadOnlyComposable
internal fun reactorListHeight(count: Long): Dp = minOf(ROW_HEIGHT * count.toFloat(), reactorListHeight())
