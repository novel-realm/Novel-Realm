// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, domain/src/main/java/tachiyomi/domain/manga/interactor/NetworkToLocalManga.kt.
// Modified for Novel Realm: manga renamed novel; a novel listed by a language variant of a site is stored under the
// source of its family (archiveofourown-fr under archiveofourown), so that both variants find one row, which keeps the
// variant, the only trace of its language.
package com.novelrealm.mobile.core.data.novellookup

import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * The novels a site listed, as local rows: each inserted, or found and refreshed while it is outside the library, in
 * one transaction for the whole list, as one page of Explorer. The query of a search says whether the variant listed
 * them: every source of a site opens an address of it, whatever the language of the novel there.
 */
class NetworkToLocalNovel(
    private val novelRepository: NovelRepository,
    private val sourceRepository: SourceRepository,
) {

    suspend operator fun invoke(novel: Novel): Novel = invoke(listOf(novel)).single()

    suspend operator fun invoke(novels: List<Novel>, query: String = ""): List<Novel> {
        val families = novels.map { it.source }.distinct().associateWith { sourceRepository.familySourceId(it) }
        val listed = query.toHttpUrlOrNull() == null

        return novelRepository.insertNetworkNovel(novels.map {
            val family = families.getValue(it.source)

            it.copy(source = family, variant = it.source.takeIf { listedBy -> listed && listedBy != family })
        })
    }
}
