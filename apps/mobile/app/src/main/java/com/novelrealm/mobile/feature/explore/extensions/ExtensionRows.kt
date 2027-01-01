// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/browse/ExtensionsScreen.kt
// (ExtensionHeader, ExtensionItem, ExtensionItemIcon, ExtensionItemMetadata and ExtensionItemActions).
// Modified for Novel Realm: the rows of the Nr* kit; a site is added with Mihon's install button, an added one opens
// its details with Mihon's settings button, or with its info button when this build cannot read it or it left the
// index; the metadata says in plain text where an installation stands and why an extension is unavailable or orphaned;
// a long press adds an extension or removes an added one, as Mihon's installs or uninstalls it.
package com.novelrealm.mobile.feature.explore.extensions

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.extension.manager.InstallStep
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.extensions.ExtensionItem
import com.novelrealm.mobile.core.data.source.index.UnavailableExtension
import com.novelrealm.mobile.core.data.source.sources.label
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.dialog.NrDialog
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgressRing
import com.novelrealm.mobile.core.designsystem.row.NrListRow
import com.novelrealm.mobile.core.designsystem.row.NrRowSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.core.ui.avatar.SourceIcon
import com.novelrealm.mobile.core.ui.avatar.SourceIconSize
import com.novelrealm.mobile.feature.explore.languages.sourceLanguageName

private const val METADATA_SEPARATOR = " • "

@Composable
internal fun ExtensionHeader(text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Row(modifier.padding(horizontal = NrSpace.lg), verticalAlignment = Alignment.CenterVertically) {
        NrText(NrTextRole.Section, text, Modifier.padding(vertical = NrSpace.sm).weight(1f))
        action()
    }
}

/** What a row of an extension does: add it or update it, stop that, open its details, open its site, and remove it. */
internal data class ExtensionRowActions(
    val add: () -> Unit,
    val cancel: () -> Unit,
    val openDetails: () -> Unit,
    val openSite: (String) -> Unit,
    val remove: () -> Unit,
)

/**
 * Mihon's `ExtensionItem`: a tap on an added extension opens its details, as its settings button does, and a tap on
 * another one adds it, as its install button does. A long press removes an added extension and adds another, as Mihon's
 * long press uninstalls or installs it.
 */
@Composable
internal fun ExtensionRow(item: ExtensionListItem.Item, actions: ExtensionRowActions, modifier: Modifier = Modifier) {
    val extension = item.extension
    val onClick = when {
        item.added -> actions.openDetails
        item.canAdd -> actions.add
        else -> null
    }

    val onLongClick = if (item.added) actions.remove else onClick

    NrListRow(NrRowSpec(extension.name, supporting = supportingText(item).takeIf { it.isNotEmpty() },
        onClick = onClick, onLongClick = onLongClick, subdued = !extension.runs, minHeight = SourceIconSize.row),
        modifier, leading = { ExtensionRowIcon(extension, item.installing) }) {
        item.buttons.forEach { button -> ExtensionButton(button, item, actions) }
    }
}

/** The logo of an extension, which draws back inside a ring while the extension is being installed. */
@Composable
private fun ExtensionRowIcon(extension: ExtensionItem, installing: Boolean) {
    val inset by animateDpAsState(if (installing) NrSpace.sm else NrSpace.none, label = "icon inset")

    Box(Modifier.size(SourceIconSize.list), contentAlignment = Alignment.Center) {
        if (installing) NrProgressRing(null, Modifier.size(SourceIconSize.list), materialColors().accentInk)

        SourceIcon(extension.name, extension.icon, Modifier.padding(inset))
    }
}

@Composable
private fun ExtensionButton(button: ExtensionButton, item: ExtensionListItem.Item, actions: ExtensionRowActions) {
    val reason = item.loadFailure
    var showing by remember(reason) { mutableStateOf(false) }
    val state = if (button == ExtensionButton.Add && !item.canAdd) NrButtonStatus.Disabled else NrButtonStatus.Ready

    NrIconButton(NrIconButtonSpec(stringResource(button.label), button.icon, state = state), {
        when (button) {
            ExtensionButton.Settings -> actions.openDetails()
            ExtensionButton.Info -> if (reason == null) actions.openDetails() else showing = true
            ExtensionButton.WebView -> item.extension.baseUrl?.let(actions.openSite)
            ExtensionButton.Add, ExtensionButton.Update, ExtensionButton.Retry -> actions.add()
            ExtensionButton.Cancel -> actions.cancel()
        }
    })

    if (showing && reason != null) {
        NrDialog(stringResource(R.string.explore_extension_load_failed_title), { showing = false }) {
            NrText(NrTextRole.Secondary, reason)
        }
    }
}

@get:StringRes
private val ExtensionButton.label: Int
    get() = when (this) {
        ExtensionButton.Settings -> R.string.explore_extension_settings_description
        ExtensionButton.Info -> R.string.explore_extension_details_description
        ExtensionButton.WebView -> R.string.explore_open_webview_label
        ExtensionButton.Add -> R.string.explore_extension_add_label
        ExtensionButton.Update -> R.string.common_update_label
        ExtensionButton.Retry -> R.string.common_retry
        ExtensionButton.Cancel -> R.string.common_cancel
    }

private val ExtensionButton.icon: ImageVector
    get() = when (this) {
        ExtensionButton.Settings -> Icons.Rounded.Settings
        ExtensionButton.Info -> Icons.Rounded.Info
        ExtensionButton.WebView -> Icons.Outlined.Public
        ExtensionButton.Add, ExtensionButton.Update -> Icons.Rounded.Download
        ExtensionButton.Retry -> Icons.Rounded.Refresh
        ExtensionButton.Cancel -> Icons.Rounded.Close
    }

/** The repository of the extension, on a line of its own as Mihon's store, then its metadata. */
@Composable
private fun supportingText(item: ExtensionListItem.Item): String =
    listOfNotNull(item.extension.repository?.title, extensionMetadata(item))
        .filter { it.isNotEmpty() }.joinToString("\n")

/**
 * Plain text for what an extension is, in the order of Mihon's metadata line: the name of its language where no header
 * gives it and its version, then where its installation stands, then why it is not loaded or whether it left its list,
 * then its content warning.
 */
@Composable
private fun extensionMetadata(item: ExtensionListItem.Item): String {
    val extension = item.extension

    return listOfNotNull(
        extension.language.takeIf { item.added && it.isNotEmpty() }?.let { sourceLanguageName(it) },
        extension.version?.let { stringResource(R.string.explore_extension_version_value, it) },
        item.step?.label?.let { stringResource(it) },
        extension.unavailable?.let { stringResource(it.label) },
        stringResource(R.string.explore_extension_filtered_label).takeIf { extension.filtered },
        stringResource(R.string.explore_extension_broken_label).takeIf { extension.failure != null },
        stringResource(R.string.explore_extension_obsolete_label).takeIf { extension.obsolete },
        stringResource(extension.rating.label).takeIf { extension.rating != ContentRating.SAFE },
    ).joinToString(METADATA_SEPARATOR)
}

@get:StringRes
private val InstallStep.label: Int?
    get() = when (this) {
        InstallStep.Pending -> R.string.explore_extension_pending_label
        InstallStep.Downloading -> R.string.explore_extension_downloading_label
        InstallStep.Installing -> R.string.explore_extension_installing_label
        is InstallStep.Failed -> null
    }

@get:StringRes
private val UnavailableExtension.Reason.label: Int
    get() = when (this) {
        UnavailableExtension.Reason.NEEDS_NEWER_APP -> R.string.explore_extension_needs_update_label
        UnavailableExtension.Reason.BROKEN -> R.string.explore_extension_broken_label
    }
