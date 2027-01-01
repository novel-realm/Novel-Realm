// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/domain/extension/interactor/
// GetExtensionsByType.kt.
// Modified for Novel Realm: an extension that does not start stays among the added ones, with its reason, as does one
// the content filter leaves out.
package com.novelrealm.mobile.core.data.source.extensions

import com.novelrealm.mobile.core.data.extension.engine.ExtensionOffer
import com.novelrealm.mobile.core.data.extension.manager.ListedExtension
import com.novelrealm.mobile.core.data.extension.manager.LoadedExtension
import com.novelrealm.mobile.core.data.extension.manager.updatesOf
import com.novelrealm.mobile.core.data.extension.repos.ExtensionRepository
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.sources.ContentFilter
import com.novelrealm.mobile.core.data.source.siteicon.LinkedIcon

/** What the member lets Explorer offer: the [languages] enabled, and the [content] allowed. */
internal data class ExtensionFilter(val languages: Set<String>, val content: ContentFilter)

/** The extensions the repositories list and those installed, with the repositories by their key. */
internal class RepositoryExtensions(
    private val listed: List<ListedExtension>,
    private val installed: List<LoadedExtension>,
    private val repositories: Map<String, ExtensionRepository>,
) {

    fun shown(filter: ExtensionFilter): Extensions {
        val offered = listed.map { it.name }.toSet()
        val updates = updatesOf(listed, installed)
        val here = installed.map { it.extension.name }.toSet()
        val (toUpdate, upToDate) = installed.map { it.item(it.extension.name !in offered, filter.content) }
            .partition { it.key in updates }

        return Extensions(toUpdate, upToDate, listed.filter { it.name !in here && filter.offers(it.offer) }
            .map { it.offer.item(it.name, repositories[it.repository]) })
    }

    private fun ExtensionFilter.offers(offer: ExtensionOffer) =
        offer.language in languages && content.offers(offer.rating)

    private fun LoadedExtension.item(obsolete: Boolean, content: ContentFilter) =
        extension.offer.item(extension.name, repositories[extension.repository])
            .copy(obsolete = obsolete, filtered = !content.loads(extension.offer.rating), failure = failure)

    private fun ExtensionOffer.item(name: String, repository: ExtensionRepository?) =
        ExtensionItem(name, title, language, site, adult = rating != ContentRating.SAFE,
            icon = icon?.let(::LinkedIcon), version = version, repository = repository)
}
