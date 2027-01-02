package com.novelrealm.mobile.core.data.novelsource

import com.novelrealm.mobile.core.data.extension.ListedExtensions
import com.novelrealm.mobile.core.data.extension.addLnReader
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val HOME = "lnreader:home"

class NovelSourcesTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun aNovelAnotherPhoneBroughtIsNamedByItsRepositoryThenReadOnceItsExtensionIsHere() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val phone = ListedExtensions("home Home all 1.0.0 personal").phone(folder.root, backgroundScope, dispatcher)
        val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "en")
        val registry = ExtensionsFixture(emptyList(), folder.root, dispatcher)
            .registry(preferences.addedExtensions, backgroundScope, installed = phone.sources)
        val fixture = DatabaseFixture.open()
        val rows = SourceRepository(fixture.handler)
        val novel = fixture.novel(sourceId = rows.ensureSource(HOME))
        val sources = NovelSources(rows, registry)
        val alone = sources.of(novel)

        phone.addLnReader()
        rows.store(phone.sources.rows.first())

        val named = sources.follow(novel).first { it.stored?.name == "Home" }

        phone.install(HOME)
        rows.store(phone.sources.rows.first())

        val read = sources.follow(novel).first { !it.stub }

        assertEquals(listOf(HOME, "Home", "Home"), listOf(alone, named, read).map { it.stored?.name })
        assertNull(named.source)
        assertEquals(false, named.stored?.installed)
        assertEquals(novel.source, read.source?.id)
        assertEquals(listOf(false, true, true), listOf(alone, named, read).map { it.personal })
        assertEquals(true, read.stored?.installed)
    }
}
