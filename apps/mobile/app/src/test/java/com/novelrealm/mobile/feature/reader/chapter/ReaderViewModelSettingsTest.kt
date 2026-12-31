package com.novelrealm.mobile.feature.reader.chapter

import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.preference.reader.ReaderPreferences
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val LARGE_FONT_SIZE = 24

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ReaderViewModelSettingsTest {
    @get:Rule val main = MainDispatcherRule()

    @Test
    fun aChangeOfTheReadingSettingsReachesTheStoreAndAResetRestoresTheDefaults() = runTest(main.dispatcher) {
        val bed = ReaderTestbed.open(this, main.dispatcher)
        val chapter = bed.database.chapters(bed.database.novel().id, 1).single()
        val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
        val viewModel = bed.viewModel(chapter.id, session)
        val store = ReaderPreferences(bed.preferences)

        viewModel.onAction(ReaderAction.UpdatePreferences { it.copy(fontSize = LARGE_FONT_SIZE) })

        viewModel.assertDisplay(ReaderSettings(fontSize = LARGE_FONT_SIZE), store)

        viewModel.onAction(ReaderAction.ResetPreferences)

        viewModel.assertDisplay(ReaderSettings.DEFAULT, store)

        val reset = requireNotNull(viewModel.uiState.value.resetId)

        viewModel.onAction(ReaderAction.UndoReset(reset))

        assertNull(viewModel.uiState.value.resetId)
        viewModel.assertDisplay(ReaderSettings(fontSize = LARGE_FONT_SIZE), store)

        viewModel.onAction(ReaderAction.ResetPreferences)
        viewModel.onAction(ReaderAction.UndoReset(reset))

        assertNotNull(viewModel.uiState.value.resetId)
        viewModel.assertDisplay(ReaderSettings.DEFAULT, store)
    }
}

private fun ReaderViewModel.assertDisplay(expected: ReaderSettings, store: ReaderPreferences) {
    assertEquals(expected, store.settings())
    assertEquals(expected, uiState.value.preferences)
}
