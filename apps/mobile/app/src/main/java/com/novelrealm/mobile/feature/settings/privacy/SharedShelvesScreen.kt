// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.settings.privacy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.SocialPreferencesRequest
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.preference.CheckboxPreferenceWidget
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed

@Composable
internal fun SharedShelvesScreen(route: SharedShelvesRoute, navigation: SharedShelvesNavigation,
    modifier: Modifier = Modifier, viewModel: PrivacyViewModel = viewModel(factory = PrivacyViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var draft by rememberSaveable { mutableStateOf<LongArray?>(null) }
    val reload = { viewModel.onAction(PrivacyAction.Load(shelves = true)) }
    ReloadEffect(onStart = reload)
    MoveWhenResumed(state.savedShelves) { navigation.onBack() }

    val shelves = state.shelves.orEmpty()
    val selection = ShelfSelection(state.preferences?.sharedShelfIds.orEmpty(), shelves, draft)
    val ready = state.canEditShelves
    val canApply = ready && selection.canApply(route.enableSharing)
    val apply = {
        viewModel.onAction(PrivacyAction.Change(SocialPreferencesRequest(
            shareLibrary = true.takeIf { route.enableSharing }, sharedShelfIds = selection.ids.sorted())))
    }

    NrSurface(NrSurfaceSpec(NrSurfaceRole.Raised, NrShape.hero), modifier) {
        Column(Modifier.padding(NrSpace.xxl)) {
            NrText(NrTextRole.Subhead, stringResource(R.string.settings_shared_shelves_title))
            Spacer(Modifier.height(NrSpace.lg))
            ShelfCheckboxes(shelves, selection.ids, ready) { id ->
                draft = selection.ids.toggleShelf(id)
            }

            if (state.busy) NrProgress(null, Modifier.fillMaxWidth())

            if (state.error != null) {
                NrButton(NrButtonSpec(stringResource(R.string.common_retry), NrButtonKind.Text), reload)
            }

            val status = if (canApply) NrButtonStatus.Ready else NrButtonStatus.Disabled

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                NrButton(NrButtonSpec(stringResource(R.string.common_cancel), NrButtonKind.Text), navigation.onBack)
                NrButton(NrButtonSpec(stringResource(R.string.common_apply), NrButtonKind.Text, status), apply)
            }
        }
    }
}


@Composable
private fun ColumnScope.ShelfCheckboxes(shelves: List<ShareableShelf>, selected: Set<Long>,
    enabled: Boolean, toggle: (Long) -> Unit) {
    LazyColumn(Modifier.weight(1f, fill = false)) {
        items(shelves, key = { it.id }) { shelf ->
            CheckboxPreferenceWidget(shelf.name, shelf.id in selected, { toggle(shelf.id) }, enabled = enabled)
        }
    }
}


private val PrivacyUiState.canEditShelves: Boolean
    get() = shelves != null && preferences != null && !busy

private fun Set<Long>.toggleShelf(id: Long): LongArray =
    (if (id in this) this - id else this + id).toLongArray()

internal class ShelfSelection(original: List<Long>, shelves: List<ShareableShelf>, draft: LongArray?) {
    private val shared = original.toSet()
    private val visible = shelves.map { it.id }.toSet()
    val ids = (shared - visible) + (draft?.toSet() ?: shared).intersect(visible)

    fun canApply(enabling: Boolean): Boolean = ids.isNotEmpty() && (enabling || ids != shared)
}
