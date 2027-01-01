package com.novelrealm.mobile.core.data.extension.identity

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class RepositoryKeyTest {

    private fun keyOf(link: String) = repositoryKeyOf(link.toHttpUrl())

    @Test
    fun aRepositoryKeepsItsNameWhenItsListMovesToAnotherBranchOrFile() {
        val raw = "https://raw.githubusercontent.com/LNReader/lnreader-plugins"

        assertEquals("lnreader", keyOf("$raw/plugins/v3.0.0/.dist/plugins.min.json"))
        assertEquals("lnreader", keyOf("$raw/refs/heads/plugins/v4.0.0/.dist/plugins.json"))
        assertEquals("lnreader", keyOf("https://github.com/lnreader/lnreader-plugins/raw/main/plugins.json"))
        assertEquals("lnreader", keyOf("https://cdn.jsdelivr.net/gh/lnreader/lnreader-plugins@main/plugins.json"))
    }

    @Test
    fun thePageOfARepositoryIsItsProjectOrTheFolderOfItsList() {
        fun pageOf(link: String) = repositoryPageOf(link.toHttpUrl())

        assertEquals("https://github.com/LNReader/lnreader-plugins",
            pageOf("https://raw.githubusercontent.com/LNReader/lnreader-plugins/plugins/v3.0.0/.dist/plugins.min.json"))
        assertEquals("https://github.com/tianshuge/extensions",
            pageOf("https://tianshuge.github.io/extensions/plugins.min.json"))
        assertEquals("https://example.org/novels/fr/", pageOf("https://example.org/novels/fr/list.json?v=2"))
    }

    @Test
    fun aRepositoryIsCalledByItsProjectOrTheAddressOfItsFolder() {
        fun titleOf(link: String) = repositoryTitleOf(link.toHttpUrl())

        assertEquals("Tianshuge/extensions",
            titleOf("https://raw.githubusercontent.com/Tianshuge/extensions/main/plugins.min.json"))
        assertEquals("novels.example.org/lists/fr", titleOf("https://novels.example.org/lists/fr/list.json"))
        assertEquals("example.org", titleOf("https://example.org/list.json"))
    }

    @Test
    fun anotherProjectOrAnotherHostIsAnotherRepository() {
        assertEquals("tianshuge.extensions", keyOf("https://tianshuge.github.io/extensions/plugins.min.json"))
        assertEquals("tianshuge.extensions",
            keyOf("https://raw.githubusercontent.com/Tianshuge/extensions/main/plugins.min.json"))
        assertEquals("example.org~novels~fr", keyOf("https://example.org/novels/fr/list.json"))
        assertNotEquals(keyOf("https://github.com/example/org/raw/main/list.json"),
            keyOf("https://example.org/list.json"))
    }
}
