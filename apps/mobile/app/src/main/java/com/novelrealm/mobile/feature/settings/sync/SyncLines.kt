package com.novelrealm.mobile.feature.settings.sync

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.date.relativeTimeLabel
import java.time.Instant

@Composable
internal fun syncScreen(onNovel: ((Long) -> Unit)?,
    viewModel: SyncLineViewModel = viewModel(factory = SyncLineViewModel.Factory)): List<Preference> {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    if (!state.visible) return emptyList()

    val title = stringResource(R.string.settings_sync_now_label)
    val summary = syncSummary(state)
    val resources = LocalResources.current
    val rows = remember(state.refusals, resources, onNovel) {
        state.refusals.map { line ->
            val id = line.novelId
            val open = if (id != null && onNovel != null) ({ onNovel(id) }) else null

            Preference.Text(line.title.resolve(resources),
                PreferenceOptions(line.reason.resolve(resources), Icons.Rounded.ErrorOutline), onClick = open)
        }
    }

    val items = remember(rows, title, summary, onNovel) {
        val sync = Preference.Text(title, PreferenceOptions(summary)) { viewModel.onAction(SyncLineAction.SyncNow) }
        val all = listOf(sync) + rows

        if (onNovel == null) all.forSearch() else all
    }

    return listOf(Preference.Group(stringResource(R.string.settings_sync_title), items))
}

// Search keys use the group and title. Index every reason even when novels share a title.
internal fun List<Preference.Text>.forSearch(): List<Preference.Text> = groupBy { it.title }.map { (title, rows) ->
    Preference.Text(title, PreferenceOptions(rows.mapNotNull { it.subtitle }.distinct().joinToString(" ")))
}

@Composable
private fun syncSummary(state: SyncLineUiState): String {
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

    return parts.joinToString(" · ")
}
