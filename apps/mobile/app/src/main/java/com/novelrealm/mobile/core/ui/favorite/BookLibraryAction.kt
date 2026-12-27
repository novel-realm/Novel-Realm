package com.novelrealm.mobile.core.ui.favorite

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillSize
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

@Immutable
sealed interface BookLibraryAction {
    data object InLibrary : BookLibraryAction
    data class Add(val onAdd: () -> Unit) : BookLibraryAction
}

@Composable
fun BookLibraryButton(action: BookLibraryAction, short: Boolean, modifier: Modifier = Modifier) {
    when (action) {
        BookLibraryAction.InLibrary -> {
            val ink = MaterialTheme.colorScheme.primary

            Row(modifier, horizontalArrangement = Arrangement.spacedBy(NrSpace.xs),
                verticalAlignment = Alignment.CenterVertically) {
                NrIcon(NrIconSpec(Icons.Filled.CollectionsBookmark, null), Modifier.size(NrSize.iconMeta), ink)
                NrText(NrTextRole.Secondary, stringResource(R.string.novel_in_library_label),
                    options = NrTextOptions(color = ink))
            }
        }
        is BookLibraryAction.Add -> {
            val label = if (short) R.string.novel_add_to_library_label else R.string.history_add_to_library_description

            NrPillButton(NrPillSpec(stringResource(label), NrPillStyle.AccentRing, size = NrPillSize.Dense,
                icon = Icons.Outlined.LibraryAdd), action.onAdd, modifier.padding(top = NrSpace.xs + NrSpace.hair))
        }
    }
}
