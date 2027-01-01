// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 762f71d, app/src/main/java/eu/kanade/presentation/more/settings/screen/browse/
// components/ExtensionStoresContent.kt (ExtensionStoresListItem).
// Modified for Novel Realm: the card of the kit; the link of the repository under its name, in place of the icon it
// does not have.
package com.novelrealm.mobile.feature.explore.repositoryedit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.elevation.NrElevation
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

/** The lines a name or a link may take in its card, past which it is cut: the copy keeps the link whole. */
private const val LINES = 2

/** What the buttons of a repository do. */
internal data class RepositoryCardActions(val openPage: () -> Unit, val copyLink: () -> Unit, val remove: () -> Unit)

@Composable
internal fun RepositoryCard(title: String, link: String, actions: RepositoryCardActions,
    modifier: Modifier = Modifier) {
    NrSurface(NrSurfaceSpec(NrSurfaceRole.Raised, NrShape.medium, NrElevation.raised), modifier) {
        Column {
            Column(Modifier.fillMaxWidth().padding(start = NrSpace.lg, top = NrSpace.lg, end = NrSpace.lg)
                .semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
                NrText(NrTextRole.Inherit, title, options = NrTextOptions(maxLines = LINES,
                    overflow = TextOverflow.Ellipsis))
                NrText(NrTextRole.Detail, link, options = NrTextOptions(maxLines = LINES,
                    overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant))
            }

            Row(Modifier.fillMaxWidth().padding(end = NrSpace.sm), horizontalArrangement = Arrangement.End) {
                NrIconButton(NrIconButtonSpec(stringResource(R.string.webview_open_in_browser_label),
                    Icons.Outlined.Public), actions.openPage)
                NrIconButton(NrIconButtonSpec(stringResource(R.string.novel_copy_link_description),
                    Icons.Outlined.ContentCopy), actions.copyLink)
                NrIconButton(NrIconButtonSpec(stringResource(R.string.explore_extension_remove_label),
                    Icons.Outlined.Delete), actions.remove)
            }
        }
    }
}
