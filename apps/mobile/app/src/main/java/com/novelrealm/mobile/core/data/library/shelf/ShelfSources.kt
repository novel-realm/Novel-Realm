package com.novelrealm.mobile.core.data.library.shelf

import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A source as the library names it: what its search reads, and its language badge. */
data class ShelfSource(val name: String, val language: String)

/**
 * The sources of the library by id, the language variants of a site included. They are read again when the extensions
 * change, never at each change of the library, as Mihon's source manager answers from memory.
 */
class ShelfSources(private val registry: SourceRegistry, private val sourceRepository: SourceRepository) {

    fun subscribe(): Flow<Map<Long, ShelfSource>> = registry.sources.map { _ ->
        sourceRepository.getAll().associate { it.id to ShelfSource(it.name, it.language) }
    }
}
