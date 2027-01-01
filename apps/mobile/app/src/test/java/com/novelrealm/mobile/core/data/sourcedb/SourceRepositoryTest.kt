package com.novelrealm.mobile.core.data.sourcedb

import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.registry.SourceRow
import com.novelrealm.mobile.core.data.source.registry.rows
import com.novelrealm.mobile.core.database.DatabaseFixture
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val ORIGINAL = "archiveofourown"
private const val VARIANT = "archiveofourown-fr"

private fun site(key: String, language: String) = SiteDefinition(
    schema = 1,
    revision = 1,
    minAppEngine = 1,
    key = key,
    name = "Archive",
    language = language,
    baseUrl = "https://archiveofourown.org",
    kotlin = "ArchiveOfOurOwn",
)

private val CATALOG = ExtensionCatalog.EMPTY.copy(
    revision = 7,
    sites = listOf(site(ORIGINAL, "en"), site(VARIANT, "fr")),
    families = mapOf(VARIANT to ORIGINAL),
)

private val LISTED = SourceRow("lnreader:royalroad", "lnreader:royalroad", "Royal Road", "en", installed = false)

class SourceRepositoryTest {

    @Test
    fun theIndexIsStoredWithTheFamilyOfEachSite() = runTest {
        val repository = SourceRepository(DatabaseFixture.open().handler)

        repository.store(CATALOG.rows())

        val variant = checkNotNull(repository.getSourceByKey(VARIANT))

        assertEquals(StoredSource(HttpSource.generateId(VARIANT), VARIANT, ORIGINAL, "Archive", "fr", true), variant)
        assertEquals(HttpSource.generateId(ORIGINAL), repository.familySourceId(variant.id))
        assertEquals(2, repository.getAll().size)
    }

    @Test
    fun aKeyAPullNamesFirstIsAStubTheIndexCompletes() = runTest {
        val repository = SourceRepository(DatabaseFixture.open().handler)
        val id = repository.ensureSource(VARIANT)

        assertEquals(StoredSource(id, VARIANT, VARIANT, VARIANT, "", false), repository.getSource(id))

        repository.store(CATALOG.rows())

        assertEquals(ORIGINAL, repository.getSource(id)?.family)
        assertEquals(true, repository.getSource(id)?.installed)
    }

    @Test
    fun anExtensionARepositoryListsNamesItsStubWithoutInstallingIt() = runTest {
        val repository = SourceRepository(DatabaseFixture.open().handler)
        val id = repository.ensureSource(LISTED.key)

        repository.store(CATALOG.rows() + LISTED)

        val named = repository.getSource(id)

        repository.store(CATALOG.rows() + LISTED.copy(installed = true))

        val installed = repository.getSource(id)

        repository.store(CATALOG.rows())

        val gone = repository.getSource(id)

        assertEquals(StoredSource(id, LISTED.key, LISTED.key, "Royal Road", "en", false), named)
        assertEquals(named?.copy(installed = true), installed)
        assertEquals(named, gone)
    }

    @Test
    fun aSiteTheIndexDropsBecomesAStub() = runTest {
        val repository = SourceRepository(DatabaseFixture.open().handler)

        repository.store(CATALOG.rows())
        repository.store(CATALOG.copy(sites = CATALOG.sites.take(1)).rows())
        repository.store(ExtensionCatalog.EMPTY.rows())

        assertEquals(false, repository.getSourceByKey(VARIANT)?.installed)
        assertEquals(true, repository.getSourceByKey(ORIGINAL)?.installed)
        assertNull(repository.getSource(-1))
    }
}
