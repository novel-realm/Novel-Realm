package com.novelrealm.mobile.feature.explore.repositories

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.extension.PhoneOfExtensions
import com.novelrealm.mobile.core.data.extension.repos.RepositoryLink
import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val RAW = "https://raw.githubusercontent.com"
private const val LNREADER = "$RAW/LNReader/lnreader-plugins/plugins/v3.0.0/.dist/plugins.min.json"
private const val OTHER = "https://novels.example.org/extensions/fr/list.json"
private const val ADD_TIMEOUT = 5_000L

/** Mihon's page of the extension stores: a card each, and the question a link that opens the app asks first. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class RepositoriesScreenTest {
    @get:Rule val screenshots = ScreenshotRule()
    @get:Rule val folder = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()
    private val phone by lazy {
        PhoneOfExtensions(folder.root, CoroutineScope(dispatcher), dispatcher, SiteStub { SiteAnswer("") })
    }

    private val offered = MutableStateFlow<String?>(null)
    private val navigation = RepositoriesNavigation({}, offered) { offered.value = null }

    private fun provideModel(vararg links: String): RepositoriesViewModel {
        runBlocking { links.forEach { phone.store.add(phone.store.find(it) as RepositoryLink.Found) } }

        return RepositoriesViewModel(phone.store)
            .also { screenshots.provide(RepositoriesViewModel::class.java, it) }
    }

    private fun RepositoriesViewModel.links() = uiState.value.repositories.map { it.link }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = SCREENSHOT_DEVICE)
    fun eachRepositoryIsACardWithItsNameAndNotItsLink() {
        provideModel(LNREADER, OTHER)

        screenshots.capture("explore-repositories", {
            screenshots.compose.onAllNodes(hasText("LNReader")).fetchSemanticsNodes().isNotEmpty()
        }) { RepositoriesScreen(navigation) }

        screenshots.compose.onNodeWithText(OTHER).assertDoesNotExist()
    }

    @Test
    fun aLinkThatOpensTheAppAddsItsRepositoryOnlyOnAYes() {
        val model = provideModel()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val add = hasText(context.getString(R.string.explore_extension_add_label)) and hasAnyAncestor(isDialog())

        offered.value = LNREADER
        screenshots.show { RepositoriesScreen(navigation) }
        screenshots.compose.onNodeWithText(LNREADER).assertExists()

        assertEquals(emptyList<String>(), model.links())
        assertEquals(null, offered.value)

        screenshots.compose.onNode(add).performClick()
        screenshots.compose.waitUntil(ADD_TIMEOUT) {
            shadowOf(Looper.getMainLooper()).idle()
            model.links().isNotEmpty()
        }

        assertEquals(listOf(LNREADER), model.links())
    }
}
