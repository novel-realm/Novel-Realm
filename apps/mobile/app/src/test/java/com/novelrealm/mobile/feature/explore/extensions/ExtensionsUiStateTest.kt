package com.novelrealm.mobile.feature.explore.extensions

import com.novelrealm.mobile.core.data.extension.manager.InstallStep
import com.novelrealm.mobile.core.data.extension.repos.ExtensionRepository
import com.novelrealm.mobile.core.data.source.extensions.ExtensionItem
import com.novelrealm.mobile.core.data.source.extensions.Extensions
import com.novelrealm.mobile.core.data.source.index.UnavailableExtension
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.feature.explore.extensions.ExtensionGroup.Added
import com.novelrealm.mobile.feature.explore.extensions.ExtensionGroup.Available
import com.novelrealm.mobile.feature.explore.extensions.ExtensionGroup.Updates
import com.novelrealm.mobile.feature.explore.extensions.ExtensionListItem.AddedHeader
import com.novelrealm.mobile.feature.explore.extensions.ExtensionListItem.Item
import com.novelrealm.mobile.feature.explore.extensions.ExtensionListItem.LanguageHeader
import com.novelrealm.mobile.feature.explore.extensions.ExtensionListItem.UpdatesHeader
import org.junit.Assert.assertEquals
import org.junit.Test

private val ALPHA = ExtensionItem("alpha", "Alpha", "en", "https://alpha.example.org")
private val LUMIERE = ExtensionItem("lumiere", "Lumière", "fr", "https://lumiere.example.org")
private val MULTI = ExtensionItem("multi", "Multi", "all", "https://polyglot.example.org")
private val TOKYO = ExtensionItem("tokyo", "Tokyo", "ja", "https://tokyo.example.org")
private val DELTA = ExtensionItem("lnreader:delta", "Delta", "en", "https://delta.example.org", version = "1.0.0",
    repository = ExtensionRepository("lnreader", "https://example.org/list", "LNReader", "test"))

class ExtensionsUiStateTest {

    private fun items(extensions: Extensions, steps: Map<String, InstallStep> = emptyMap(), query: String? = null) =
        extensionItems(extensions, steps, query)

    @Test
    fun languageCodesWithTheSameDisplayNameKeepBothExtensions() {
        val pair = listOf(ALPHA.copy(language = "zh-CN"), DELTA.copy(language = "zh-Hans"))
        val rows = items(Extensions(available = pair))

        assertEquals(pair.toSet(), rows.filterIsInstance<Item>().map { it.extension }.toSet())
    }

    @Test
    fun aSourceNumberFindsItsExtensionEvenWhenTwoHaveTheSameName() {
        val twin = DELTA.copy(name = ALPHA.name)
        val id = HttpSource.generateId(twin.key)

        assertEquals(listOf(twin), listOf(ALPHA, twin).filter(searchPredicate("missing, $id")))
    }

    @Test
    fun theAddedSitesComeFirstThenTheOthersByLanguage() {
        val items = items(Extensions(added = listOf(TOKYO), available = listOf(LUMIERE, ALPHA, MULTI)))

        assertEquals(
            listOf(AddedHeader, Item(TOKYO, Added), LanguageHeader("all"), Item(MULTI, Available),
                LanguageHeader("en"), Item(ALPHA, Available), LanguageHeader("fr"), Item(LUMIERE, Available)),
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
        val items = items(Extensions(available = listOf(ALPHA)), query = "alpha")

        assertEquals(listOf(LanguageHeader("en"), Item(ALPHA, Available)), items)
    }

    @Test
    fun anAddedSiteShowsOnlyItsSettingsAndOneTheAppCannotReadItsInfo() {
        val broken = ALPHA.copy(unavailable = UnavailableExtension.Reason.BROKEN)
        val orphaned = ExtensionItem("gone", "Gone", "en", obsolete = true)

        assertEquals(listOf(ExtensionButton.Settings), Item(ALPHA, Added).buttons)
        assertEquals(listOf(ExtensionButton.Info), Item(broken, Added).buttons)
        assertEquals(listOf(ExtensionButton.Info), Item(orphaned, Added).buttons)
    }

    @Test
    fun anotherSiteShowsItsWebViewThenItsAddWhichASiteTheAppCannotReadDisables() {
        val future = ExtensionItem("future", "Future", "fr", unavailable = UnavailableExtension.Reason.NEEDS_NEWER_APP)

        assertEquals(listOf(ExtensionButton.WebView, ExtensionButton.Add), Item(ALPHA, Available).buttons)
        assertEquals(listOf(ExtensionButton.Add), Item(future, Available).buttons)
        assertEquals(listOf(true, false, false), listOf(Item(ALPHA, Available), Item(future, Available),
            Item(ALPHA, Added)).map { it.canAdd })
    }

    @Test
    fun theUpdatesLeadTheListEachWithItsUpdateButton() {
        val items = items(Extensions(updates = listOf(DELTA), added = listOf(ALPHA)))

        assertEquals(listOf(UpdatesHeader, Item(DELTA, Updates), AddedHeader, Item(ALPHA, Added)), items)
        assertEquals(listOf(ExtensionButton.Settings, ExtensionButton.Update), Item(DELTA, Updates).buttons)
    }

    @Test
    fun anInstallationCanOnlyBeCancelledAndAFailureTriedAgain() {
        val running = items(Extensions(available = listOf(DELTA)), mapOf(DELTA.key to InstallStep.Downloading))
        val failed = items(Extensions(available = listOf(DELTA)), mapOf(DELTA.key to InstallStep.Failed()))

        assertEquals(listOf(ExtensionButton.Cancel), (running.last() as Item).buttons)
        assertEquals(listOf(ExtensionButton.WebView, ExtensionButton.Retry), (failed.last() as Item).buttons)
    }

    @Test
    fun aBrokenProgramHasItsReasonBesideRetryUntilAnotherAttempt() {
        val reason = "It does not start"
        val failed = Item(DELTA, Available, InstallStep.Failed(reason))
        val retry = failed.copy(step = InstallStep.Pending)

        assertEquals(listOf(ExtensionButton.Info, ExtensionButton.Retry), failed.buttons)
        assertEquals(reason, failed.loadFailure)
        assertEquals(listOf(ExtensionButton.Cancel), retry.buttons)
        assertEquals(null, retry.loadFailure)
    }

    @Test
    fun anExtensionThatDoesNotStartOpensItsInfoAndAnOrphanedOneThatRunsItsSettings() {
        val failed = DELTA.copy(failure = "It does not start")
        val orphaned = DELTA.copy(obsolete = true)

        assertEquals(listOf(ExtensionButton.Info), Item(failed, Added).buttons)
        assertEquals(listOf(ExtensionButton.Settings), Item(orphaned, Added).buttons)
    }

    @Test
    fun theRowsNameTheirRepositoryOnceThereAreSeveral() {
        val repository = ExtensionRepository("other", "https://example.com/list", "someone/plugins", "test")
        val other = DELTA.copy(key = "other:moon", name = "Moon", repository = repository)

        assertEquals(emptyList<String>(), named(Extensions(available = listOf(ALPHA, DELTA))))
        assertEquals(listOf("Alpha", "Delta", "Moon"), named(Extensions(available = listOf(ALPHA, DELTA, other))))
    }

    @Test
    fun aSiteReadTwiceNamesTheRepositoryOfEachRow() {
        val twin = ALPHA.copy(key = "lnreader:alpha", repository = DELTA.repository)

        assertEquals(listOf("Alpha", "Alpha"),
            named(Extensions(added = listOf(ALPHA), available = listOf(twin, DELTA))))
    }

    private fun named(extensions: Extensions) =
        items(extensions).filterIsInstance<Item>().filter { it.namesRepository }.map { it.extension.name }
}
