package com.novelrealm.mobile.feature.explore.repositories

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.extension.PhoneOfExtensions
import com.novelrealm.mobile.core.data.extension.repos.RepositoryLink
import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val LINK = "https://raw.githubusercontent.com/lnreader/lnreader-plugins/v3/list"
private const val OTHER = "https://example.org/list"
private const val CODE = "https://files.test/alpha"

class RepositoriesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val answers = mapOf(LINK to "alpha Alpha en 1.0.0", OTHER to "beta Beta en 1.0.0", CODE to "code")
    private var offline = false

    private val site = SiteStub { request ->
        if (offline) throw IOException("Offline")

        answers[request.url.toString()]?.let(::SiteAnswer)
    }

    private fun TestScope.phone() = PhoneOfExtensions(folder.root, backgroundScope,
        StandardTestDispatcher(testScheduler), site)

    /** Does [actions], then waits for the page to be as [reached] says, the site answering on a thread of its own. */
    private suspend fun RepositoriesViewModel.after(vararg actions: RepositoriesAction,
        reached: (RepositoriesUiState) -> Boolean): RepositoriesUiState {
        actions.forEach(::onAction)

        return uiState.first(reached)
    }

    private fun RepositoriesUiState.titles() = repositories.map { it.title }

    private val RepositoriesUiState.entry get() = dialog as? RepositoryDialog.Add

    private val typing = RepositoriesAction.ShowDialog(RepositoryDialog.Add())
    private val add = RepositoriesAction.Add(LINK)

    @Test
    fun aLinkThatIsAListAddsItsRepositoryAndClosesTheDialog() = runTest {
        val model = RepositoriesViewModel(phone().store)
        val added = model.after(typing, add) { it.dialog == null && !it.isEmpty }

        assertEquals(listOf("LNReader"), added.titles())
    }

    @Test
    fun aLinkRefusedSaysWhyAndMayBeTriedAgain() = runTest {
        val model = RepositoriesViewModel(phone().store)

        offline = true

        val refused = model.after(typing, add) { it.entry?.refused != null }
        val again = model.after(add) { it.entry?.refused?.attempt == 2 }

        offline = false

        val added = model.after(add) { it.dialog == null }

        assertEquals(UiText.Resource(R.string.explore_repository_no_answer_error), refused.entry?.refused?.reason)
        assertEquals(false, again.entry?.adding)
        assertEquals(listOf("LNReader"), added.titles())
    }

    @Test
    fun closingTheDialogGivesUpOnTheLinkBeingRead() = runTest {
        val model = RepositoriesViewModel(phone().store)

        model.after(typing, add) { it.entry?.adding == true }

        val closed = model.after(RepositoriesAction.DismissDialog) { it.dialog == null }

        // The other link is read to its end, by when the one given up would have been added too.
        val other = model.after(typing, RepositoriesAction.Add(OTHER)) { !it.isEmpty && it.dialog == null }

        assertEquals(emptyList<String>(), closed.titles())
        assertEquals(listOf(OTHER), other.repositories.map { it.link })
    }

    @Test
    fun aRepositoryRemovedLeavesItsExtensionsInstalled() = runTest {
        val phone = phone()
        val model = RepositoriesViewModel(phone.store)

        phone.store.add(phone.store.find(LINK) as RepositoryLink.Found)
        phone.install("lnreader:alpha")
        model.after { !it.isEmpty }

        val removed = model.after(RepositoriesAction.Remove("lnreader")) { it.isEmpty }

        assertEquals(emptyList<String>(), removed.titles())
        assertEquals(listOf("lnreader:alpha"), phone.manager.installed().map { it.extension.name })
    }

    @Test
    fun aRefreshARepositoryDoesNotAnswerSaysSoAndKeepsIt() = runTest {
        val phone = phone()
        val model = RepositoriesViewModel(phone.store)

        phone.store.add(phone.store.find(LINK) as RepositoryLink.Found)
        offline = true

        val refreshed = model.after(RepositoriesAction.Refresh) { it.notices.isNotEmpty() && !it.isRefreshing }

        assertEquals(listOf("LNReader"), refreshed.titles())
    }

    @Test
    fun aLinkCanBeRetriedWhenThePhoneCannotStoreTheList() = runTest {
        val model = RepositoriesViewModel(phone().store)
        val blocked = folder.newFile("lists")

        val refused = model.after(typing, add) { it.entry?.refused != null }

        blocked.delete()

        val added = model.after(add) { !it.isEmpty }

        assertEquals(false, refused.entry?.adding)
        assertEquals(listOf("LNReader"), added.titles())
    }

    @Test
    fun aFailedRemovalKeepsTheRepositoryAndItsOffers() = runTest {
        val phone = phone()
        val model = RepositoriesViewModel(phone.store)

        phone.store.add(phone.store.find(LINK) as RepositoryLink.Found)
        model.after { !it.isEmpty }
        folder.root.resolve("repositories.json").delete()
        folder.newFolder("repositories.json")

        val failed = model.after(RepositoriesAction.Remove("lnreader")) { it.notices.isNotEmpty() }

        assertEquals(listOf("LNReader"), failed.titles())
        assertEquals("alpha Alpha en 1.0.0", folder.root.resolve("lists/lnreader").readText())
    }
}
