package com.novelrealm.mobile.feature.explore.extensions

import com.novelrealm.mobile.core.data.source.extensions.ExtensionItem
import com.novelrealm.mobile.core.data.source.extensions.Extensions
import com.novelrealm.mobile.core.data.source.index.UnavailableExtension
import com.novelrealm.mobile.feature.explore.extensions.ExtensionListItem.AddedHeader
import com.novelrealm.mobile.feature.explore.extensions.ExtensionListItem.Item
import com.novelrealm.mobile.feature.explore.extensions.ExtensionListItem.LanguageHeader
import org.junit.Assert.assertEquals
import org.junit.Test

private val ALPHA = ExtensionItem("alpha", "Alpha", "en", "https://alpha.example.org")
private val LUMIERE = ExtensionItem("lumiere", "Lumière", "fr", "https://lumiere.example.org")
private val MULTI = ExtensionItem("multi", "Multi", "all", "https://polyglot.example.org")
private val TOKYO = ExtensionItem("tokyo", "Tokyo", "ja", "https://tokyo.example.org")

class ExtensionsUiStateTest {

    @Test
    fun theAddedSitesComeFirstThenTheOthersByLanguage() {
        val items = extensionItems(Extensions(added = listOf(TOKYO), available = listOf(LUMIERE, ALPHA, MULTI)), query = null)

        assertEquals(
            listOf(AddedHeader, Item(TOKYO, added = true), LanguageHeader("all"), Item(MULTI, added = false),
                LanguageHeader("en"), Item(ALPHA, added = false), LanguageHeader("fr"), Item(LUMIERE, added = false)),
            items,
        )
    }

    @Test
    fun aSearchMatchesAnyOfItsTermsInTheNameOrTheAddress() {
        val all = listOf(ALPHA, LUMIERE, MULTI, TOKYO)

        assertEquals(listOf(ALPHA, TOKYO), all.filter(searchPredicate("ALPH, tokyo")))
        assertEquals(listOf(MULTI), all.filter(searchPredicate("polyglot")))
        assertEquals(all, all.filter(searchPredicate(" , ")))
    }

    @Test
    fun withNothingAddedTheListHasNoAddedHeader() {
        val items = extensionItems(Extensions(available = listOf(ALPHA)), query = "alpha")

        assertEquals(listOf(LanguageHeader("en"), Item(ALPHA, added = false)), items)
    }

    @Test
    fun anAddedSiteShowsOnlyItsSettingsAndOneTheAppCannotReadItsInfo() {
        val broken = ALPHA.copy(unavailable = UnavailableExtension.Reason.BROKEN)
        val orphaned = ExtensionItem("gone", "Gone", "en", obsolete = true)

        assertEquals(listOf(ExtensionButton.Settings), Item(ALPHA, added = true).buttons)
        assertEquals(listOf(ExtensionButton.Info), Item(broken, added = true).buttons)
        assertEquals(listOf(ExtensionButton.Info), Item(orphaned, added = true).buttons)
    }

    @Test
    fun anotherSiteShowsItsWebViewThenItsAddWhichASiteTheAppCannotReadDisables() {
        val future = ExtensionItem("future", "Future", "fr", unavailable = UnavailableExtension.Reason.NEEDS_NEWER_APP)

        assertEquals(listOf(ExtensionButton.WebView, ExtensionButton.Add), Item(ALPHA, added = false).buttons)
        assertEquals(listOf(ExtensionButton.Add), Item(future, added = false).buttons)
        assertEquals(listOf(true, false, false), listOf(Item(ALPHA, added = false), Item(future, added = false),
            Item(ALPHA, added = true)).map { it.canAdd })
    }
}
