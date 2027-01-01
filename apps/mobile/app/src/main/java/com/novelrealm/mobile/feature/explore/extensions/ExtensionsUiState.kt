// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/extension/
// ExtensionsViewModel.kt (State, the groups and searchQueryPredicate) and
// app/src/main/java/eu/kanade/presentation/browse/ExtensionUiModel.kt, and the choice of the buttons of
// app/src/main/java/eu/kanade/presentation/browse/ExtensionsScreen.kt (ExtensionItemActions).
// Modified for Novel Realm: the added sites, then the others by language, with no update or untrusted group, so no
// update, retry or trust button.
package com.novelrealm.mobile.feature.explore.extensions

import com.novelrealm.mobile.core.data.source.extensions.ExtensionItem
import com.novelrealm.mobile.core.data.source.extensions.Extensions
import com.novelrealm.mobile.core.data.source.sources.SourceLanguages
import com.novelrealm.mobile.core.designsystem.notice.NrNotice

data class ExtensionsUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val searchQuery: String? = null,
    val items: List<ExtensionListItem> = emptyList(),
    /** A refresh of the index that failed, the list kept as it was. */
    val notices: List<NrNotice> = emptyList(),
) {
    val isEmpty: Boolean get() = items.isEmpty()
}

/** A row of the list of extensions: the header of a group, or a site. */
sealed interface ExtensionListItem {

    data object AddedHeader : ExtensionListItem

    data class LanguageHeader(val language: String) : ExtensionListItem

    data class Item(val extension: ExtensionItem, val added: Boolean) : ExtensionListItem {

        /**
         * Mihon's `ExtensionItemActions`: an added site its settings, which open its details, or Mihon's details of
         * an extension not loaded when the app cannot read it or it left the index; another site its WebView, when it
         * has an address, then its install.
         */
        val buttons: List<ExtensionButton>
            get() = when {
                added && (extension.unavailable != null || extension.obsolete) -> listOf(ExtensionButton.Info)
                added -> listOf(ExtensionButton.Settings)
                else -> listOfNotNull(ExtensionButton.WebView.takeIf { extension.baseUrl != null }, ExtensionButton.Add)
            }

        /** Whether the site can be added: Mihon's install of an available extension, which this build can read. */
        val canAdd: Boolean get() = !added && extension.unavailable == null
    }
}

/** A button of a row of the list of extensions, in Mihon's order. */
enum class ExtensionButton { Settings, Info, WebView, Add }

internal fun extensionItems(extensions: Extensions, query: String?): List<ExtensionListItem> {
    val matches = searchPredicate(query.orEmpty())
    val added = (extensions.updates + extensions.added).filter(matches).map { ExtensionListItem.Item(it, added = true) }
    val byLanguage = extensions.available.filter(matches).groupBy { it.language }
        .toSortedMap(SourceLanguages.order)
        .flatMap { (language, sites) ->
            listOf(ExtensionListItem.LanguageHeader(language)) + sites.map { ExtensionListItem.Item(it, added = false) }
        }

    return (if (added.isEmpty()) emptyList() else listOf(ExtensionListItem.AddedHeader) + added) + byLanguage
}

/** Mihon's search of the extensions: any of the comma-separated terms, in the name or the address of the site. */
internal fun searchPredicate(query: String): (ExtensionItem) -> Boolean {
    val terms = query.split(",").map { it.trim() }.filterNot { it.isBlank() }

    if (terms.isEmpty()) return { true }

    return { extension ->
        terms.any { term ->
            extension.name.contains(term, ignoreCase = true) ||
                extension.baseUrl?.contains(term, ignoreCase = true) == true
        }
    }
}
