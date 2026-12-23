package com.novelrealm.mobile.feature.settings.sync

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preference.TextPreferenceWidget
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.date.relativeTimeLabel
import java.time.Instant

private const val SYNC_LINE_KEY = "sync"

/**
 * The sync, first in the Settings while an account is signed in: its quiet line, then what the server refused, each
 * with its reason. The first item stays when there is nothing to show: one added later would sit above the screen.
 */
internal fun LazyListScope.syncLines(state: SyncLineUiState, onSyncNow: () -> Unit, onNovel: (Long) -> Unit) {
    item(key = SYNC_LINE_KEY) { if (state.visible) SyncLine(state, onSyncNow = onSyncNow) }

    if (state.visible) items(state.refusals) { RefusalLine(it, onNovel) }
}

/** "Last sync: 2 d ago · 37 changes waiting · 2 refused". A tap syncs now. */
@Composable
private fun SyncLine(state: SyncLineUiState, modifier: Modifier = Modifier, onSyncNow: () -> Unit) {
    val last = state.lastSyncAt?.let { relativeTimeLabel(Instant.ofEpochMilli(it).toString()).resolve() }
    val refused = state.refusals.size
    val parts = listOfNotNull(
        last?.let { stringResource(R.string.settings_sync_last_label, it) }
            ?: stringResource(R.string.settings_sync_never_label),
        pluralStringResource(R.plurals.settings_sync_pending_count, state.pending.toInt(), state.pending)
            .takeIf { state.pending > 0 },
        pluralStringResource(R.plurals.settings_sync_refused_count, refused, refused).takeIf { refused > 0 },
        stringResource(R.string.settings_sync_failing_label).takeIf { state.failing },
    )

    TextPreferenceWidget(stringResource(R.string.settings_sync_title), modifier,
        PreferenceOptions(parts.joinToString(" · "), Icons.Rounded.Sync), onSyncNow)
}

/** The novel refused and why. A tap opens it, where the member can correct it. */
@Composable
private fun RefusalLine(line: SyncRefusalLine, onNovel: (Long) -> Unit, modifier: Modifier = Modifier) {
    TextPreferenceWidget(line.title.resolve(), modifier,
        PreferenceOptions(line.reason.resolve(), Icons.Rounded.ErrorOutline), line.novelId?.let { { onNovel(it) } })
}
