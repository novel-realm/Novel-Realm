// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/browse/ExtensionDetailsScreen.kt
// (DetailsHeader, InfoText and InfoDivider).
// Modified for Novel Realm: the texts and buttons of the Nr* kit; the address of the site where Mihon shows the
// package, and its key when it has none; the version of a site is the revision of its file; 18+ is the warning, with no
// dialog; « Remove » takes the place of « Uninstall », with no « App info », incognito mode or debug copy.
package com.novelrealm.mobile.feature.explore.extensiondetails

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.extensions.ExtensionItem
import com.novelrealm.mobile.core.data.source.sources.label
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrNovelGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.surface.NrVerticalDivider
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.avatar.SourceIcon
import com.novelrealm.mobile.core.ui.opening.openInBrowser
import com.novelrealm.mobile.feature.explore.languages.sourceLanguageName

/** The extension by its icon, name, address and repository, its version, language and warning, and its removal. */
@Composable
internal fun ExtensionDetailsHeader(extension: ExtensionItem, onRemove: () -> Unit) {
    Column {
        Column(Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg).padding(top = NrSpace.lg, bottom = NrSpace.sm),
            horizontalAlignment = Alignment.CenterHorizontally) {
            SourceIcon(extension.name, extension.icon, size = NrNovelGeometry.extensionIcon)
            NrText(NrTextRole.Title, extension.name)
            NrText(NrTextRole.Secondary, extension.baseUrl?.let(::siteAddress) ?: extension.key)
            extension.repository?.let { RepositoryName(it.title, it.page) }
        }

        ExtensionFacts(extension)

        Row(Modifier.padding(horizontal = NrSpace.lg).padding(top = NrSpace.sm)) {
            NrButton(NrButtonSpec(stringResource(R.string.explore_extension_remove_label), NrButtonKind.Secondary),
                onRemove, Modifier.weight(1f))
        }

        NrDivider(Modifier.padding(top = NrSpace.sm))
    }
}

/** Mihon's store of an extension, whose name opens its page in the browser. */
@Composable
private fun RepositoryName(title: String, page: String) {
    val context = LocalContext.current

    NrText(NrTextRole.Label, title, Modifier.clip(NrShape.small)
        .clickable { context.openInBrowser(page) }
        .padding(horizontal = NrSpace.xs, vertical = NrSpace.hair))
}

@Composable
private fun ExtensionFacts(extension: ExtensionItem) {
    val rating = stringResource(extension.rating.label)
    val facts = listOfNotNull(
        extension.version?.let { it to stringResource(R.string.explore_extension_version_label) },
        extension.language.takeIf { it.isNotEmpty() }
            ?.let { sourceLanguageName(it) to stringResource(R.string.explore_extension_language_label) },
        (rating to stringResource(R.string.explore_extension_warning_label))
            .takeIf { extension.rating != ContentRating.SAFE },
    )

    Row(Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg, vertical = NrSpace.sm),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        facts.forEachIndexed { index, (value, label) ->
            if (index > 0) NrVerticalDivider(Modifier.padding(horizontal = NrSpace.sm).height(NrSpace.xxl))

            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                NrText(NrTextRole.Item, value)
                NrText(NrTextRole.Meta, label)
            }
        }
    }
}

/** The address of a site without its scheme or its last slash, as « brumes.example.org ». */
private fun siteAddress(url: String): String = url.substringAfter("://").trimEnd('/')
