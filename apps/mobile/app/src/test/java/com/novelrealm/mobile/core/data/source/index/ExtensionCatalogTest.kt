package com.novelrealm.mobile.core.data.source.index

import org.junit.Assert.assertEquals
import org.junit.Test

private fun siteFile(key: String, language: String) =
    """{"schema":1,"revision":1,"minAppEngine":1,"key":"$key","name":"Archive","language":"$language",""".plus(
        """"baseUrl":"https://archiveofourown.org","kotlin":"ArchiveOfOurOwn"}""",
    ).encodeToByteArray()

private val INDEX = """
    {"schema":1,"revision":7,"minAppEngine":1,"sites":[
      {"key":"archiveofourown","path":"sites/en/archiveofourown.json","revision":1,"minAppEngine":1,"sha256":"a"},
      {"key":"archiveofourown-fr","path":"sites/fr/archiveofourown-fr.json","revision":1,"minAppEngine":1,
       "sha256":"b","identity":"archiveofourown"}
    ]}
""".trimIndent().encodeToByteArray()

/** An index of one site that follows the theme `future`, which needs the engine [themeEngine] of the app. */
private fun themedIndex(themeEngine: Int) = """
    {"schema":1,"revision":7,"minAppEngine":1,
      "themes":[{"key":"future","path":"themes/future.json","revision":1,"minAppEngine":$themeEngine,"sha256":"t"}],
      "sites":[{"key":"themed","path":"sites/en/themed.json","revision":1,"minAppEngine":1,"sha256":"s",
        "name":"Themed","language":"en"}]}
""".trimIndent().encodeToByteArray()

private val THEMED_FILE = """{"schema":1,"revision":1,"minAppEngine":1,"key":"themed","name":"Themed",""".plus(
    """"language":"en","baseUrl":"https://themed.example.org","theme":"future"}""").encodeToByteArray()

class ExtensionCatalogTest {

    private val catalog = assembleCatalog(
        indexes = listOf(ExtensionDecoder.index(INDEX)),
        bytesOf = { entry -> siteFile(entry.key, if (entry.key.endsWith("-fr")) "fr" else "en") },
        reads = { _, _ -> true },
        hasIcon = { false },
    )

    @Test
    fun aVariantKeyMapsToItsFamily() {
        assertEquals("archiveofourown", catalog.familyOf("archiveofourown-fr"))
    }

    @Test
    fun aSiteWithoutIdentityIsItsOwnFamily() {
        assertEquals("archiveofourown", catalog.familyOf("archiveofourown"))
        assertEquals("unknown-site", catalog.familyOf("unknown-site"))
    }

    @Test
    fun aSiteWhoseThemeIsUnusableIsUnavailableForTheSameReason() {
        val reasons = listOf(1, AppEngine.VERSION + 1).map { engine ->
            val themed = assembleCatalog(listOf(ExtensionDecoder.index(themedIndex(engine))),
                bytesOf = { entry -> THEMED_FILE.takeIf { entry.key == "themed" } }, reads = { _, _ -> true },
                hasIcon = { false })

            themed.sites to themed.unavailable.single { it.key == "themed" }.reason
        }

        assertEquals(listOf(UnavailableExtension.Reason.BROKEN, UnavailableExtension.Reason.NEEDS_NEWER_APP)
            .map { emptyList<Any>() to it }, reasons)
    }

    @Test
    fun aSiteThisBuildDoesNotReadNeedsANewerApp() {
        val unread = assembleCatalog(
            indexes = listOf(ExtensionDecoder.index(INDEX)),
            bytesOf = { entry -> siteFile(entry.key, if (entry.key.endsWith("-fr")) "fr" else "en") },
            reads = { site, _ -> site.language == "en" },
            hasIcon = { false },
        )

        assertEquals(listOf("archiveofourown"), unread.sites.map { it.key })
        assertEquals(listOf("archiveofourown-fr" to UnavailableExtension.Reason.NEEDS_NEWER_APP),
            unread.unavailable.map { it.key to it.reason })
    }
}
