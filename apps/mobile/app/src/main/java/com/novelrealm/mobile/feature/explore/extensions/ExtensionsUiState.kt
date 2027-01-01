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
// Modified for Novel Realm: the sites of the app and the extensions of the repositories in the same groups, with no
// untrusted group, so no trust button; an extension that does not start stays among the added ones.
package com.novelrealm.mobile.feature.explore.extensions

import com.novelrealm.mobile.core.data.extension.manager.InstallStep
import com.novelrealm.mobile.core.data.source.extensions.ExtensionItem
import com.novelrealm.mobile.core.data.source.extensions.Extensions
import com.novelrealm.mobile.core.data.source.sources.SourceLanguages
import com.novelrealm.mobile.core.designsystem.notice.NrNotice

data class ExtensionsUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val searchQuery: String? = null,
    val updates: Int = 0,
    val items: List<ExtensionListItem> = emptyList(),
    /** A refresh of the index or of a repository that failed, the list kept as it was. */
    val notices: List<NrNotice> = emptyList(),
) {
    val isEmpty: Boolean get() = items.isEmpty()
}

/** A row of the list of extensions: the header of a group, or an extension. */
sealed interface ExtensionListItem {

    data object UpdatesHeader : ExtensionListItem

    data object AddedHeader : ExtensionListItem

    data class LanguageHeader(val language: String) : ExtensionListItem

    /**
     * An [extension] in its [group], with the [step] of its installation while one runs or once it failed. The row
     * [namesRepository] when nothing else tells the extension from one of another repository.
     */
    data class Item(
        val extension: ExtensionItem,
        val group: ExtensionGroup,
        val step: InstallStep? = null,
        val namesRepository: Boolean = false,
    ) : ExtensionListItem {
        val added: Boolean get() = group != ExtensionGroup.Available

        val loadFailure: String? get() = (step as? InstallStep.Failed)?.reason

        val installing: Boolean get() = step != null && step !is InstallStep.Failed

        /**
         * Mihon's `ExtensionItemActions`: a cancel while the extension is being installed; else for an added one its
         * settings, which open its details, or Mihon's details of an extension not loaded when it cannot be read, and
         * for another one its WebView, when it has an address; then its install, its update, or a retry.
         */
        val buttons: List<ExtensionButton>
            get() = if (installing) listOf(ExtensionButton.Cancel) else listOfNotNull(
                when {
                    loadFailure != null -> ExtensionButton.Info
                    added && extension.runs -> ExtensionButton.Settings
                    added -> ExtensionButton.Info
                    else -> ExtensionButton.WebView.takeIf { extension.baseUrl != null }
                },
                when {
                    step is InstallStep.Failed -> ExtensionButton.Retry
                    group == ExtensionGroup.Updates -> ExtensionButton.Update
                    group == ExtensionGroup.Available -> ExtensionButton.Add
                    else -> null
                },
            )

        /** Whether the extension can be added: Mihon's install of an available extension, which this build can read. */
        val canAdd: Boolean get() = !added && extension.unavailable == null
    }
}

/** The groups of Mihon's `Extensions`, in the order of the list. */
enum class ExtensionGroup { Updates, Added, Available }

/** A button of a row of the list of extensions, in Mihon's order. */
enum class ExtensionButton { Settings, Info, WebView, Add, Update, Retry, Cancel }

internal fun extensionItems(extensions: Extensions, steps: Map<String, InstallStep>, query: String?):
    List<ExtensionListItem> {
    val alike = extensions.alike()
    val matches = searchPredicate(query.orEmpty())
    val rows = { found: List<ExtensionItem>, group: ExtensionGroup ->
        found.filter(matches).map { ExtensionListItem.Item(it, group, steps[it.key], it.key in alike) }
    }

    val byLanguage = rows(extensions.available, ExtensionGroup.Available).groupBy { it.extension.language }
        .toSortedMap(SourceLanguages.order)

    return rows(extensions.updates, ExtensionGroup.Updates).under(ExtensionListItem.UpdatesHeader) +
        rows(extensions.added, ExtensionGroup.Added).under(ExtensionListItem.AddedHeader) +
        byLanguage.flatMap { (language, items) -> items.under(ExtensionListItem.LanguageHeader(language)) }
}

private fun List<ExtensionListItem>.under(header: ExtensionListItem): List<ExtensionListItem> =
    if (isEmpty()) emptyList() else listOf(header) + this

/**
 * The keys of the extensions whose row names their repository: all of them once there are several repositories, as
 * Mihon names its stores, else those that share their name and their language with another one, such as a site of the
 * app.
 */
private fun Extensions.alike(): Set<String> {
    val all = updates + added + available

    if (all.mapNotNull { it.repository?.key }.distinct().size > 1) return all.map { it.key }.toSet()

    return all.groupBy { it.name.lowercase() to it.language }.values.filter { it.size > 1 }.flatten()
        .map { it.key }.toSet()
}

/** Mihon's search of the extensions: any of the comma-separated terms, in the name, address or source number. */
internal fun searchPredicate(query: String): (ExtensionItem) -> Boolean {
    val terms = query.split(",").map { it.trim() }.filterNot { it.isBlank() }

    if (terms.isEmpty()) return { true }

    return { extension ->
        terms.any { term ->
            extension.name.contains(term, ignoreCase = true) ||
                extension.baseUrl?.contains(term, ignoreCase = true) == true ||
                term.toLongOrNull()?.let { it == extension.sourceId } == true
        }
    }
}
