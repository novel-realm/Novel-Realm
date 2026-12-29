package com.novelrealm.mobile.feature.reader.settings

import com.novelrealm.client.api.MemberProfileApi
import com.novelrealm.client.model.SocialPreferencesRequest
import com.novelrealm.client.model.SocialPreferencesResponse
import com.novelrealm.client.model.SpoilerMode
import com.novelrealm.mobile.core.network.isConnectionFailure
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.preference.reader.ReaderFont
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.core.preference.reader.ReaderPreferences
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.preference.reader.ReaderTheme
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class ReaderSettingsViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val base = BasePreferences(InMemoryPreferenceStore())
    private val sent = mutableListOf<SocialPreferencesRequest>()
    private var reading = true

    private fun members(saved: SpoilerMode = SpoilerMode.READING, offline: Boolean = false): MemberRepository {
        val profiles = object : MemberProfileApi by unusedApi<MemberProfileApi>() {
            override suspend fun preferences() =
                if (reading) preferences(saved) else throw IOException("offline")

            override suspend fun updatePreferences(socialPreferencesRequest: SocialPreferencesRequest):
                SocialPreferencesResponse {
                sent += socialPreferencesRequest

                if (offline) throw IOException("offline")

                return preferences(socialPreferencesRequest.spoilers ?: saved)
            }
        }

        return MemberRepository(profiles, unusedApi())
    }

    private fun preferences(spoilers: SpoilerMode) = SocialPreferencesResponse(privateProfile = false,
        shareLibrary = false, sharedShelfIds = emptyList(), showcaseNovelIds = emptyList(), showComments = false,
        showStats = false, accent = null, pinnedPostId = null, spoilers = spoilers)

    @Test
    fun privateReadingSurvivesAReaderDisplayResetAndReopeningSettings() = runTest {
        val store = ReaderPreferences(InMemoryPreferenceStore())
        val model = ReaderSettingsViewModel(store, members(), base)

        model.onAction(ReaderSettingsAction.PrivateReading(true))
        model.onAction(ReaderSettingsAction.Reset)

        val reopened = ReaderSettingsViewModel(store, members(), base)

        assertEquals(true, reopened.uiState.value.privateReading)
        assertEquals(emptyList<SocialPreferencesRequest>(), sent)
    }

    @Test
    fun theSpoilerSettingShowsTheChoiceOfTheAccountAndSavesANewOne() = runTest {
        val store = ReaderPreferences(InMemoryPreferenceStore())
        val model = ReaderSettingsViewModel(store, members(SpoilerMode.ALWAYS), base)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }

        assertEquals(SpoilerMode.ALWAYS, model.uiState.value.spoilers)

        model.onAction(ReaderSettingsAction.Spoilers(SpoilerMode.NEVER))

        assertEquals(SpoilerMode.NEVER, model.uiState.value.spoilers)
        assertEquals(listOf(SocialPreferencesRequest(spoilers = SpoilerMode.NEVER)), sent)
    }

    @Test
    fun aSpoilerChoiceTheServerRefusesGoesBackToTheLastOne() = runTest {
        val store = ReaderPreferences(InMemoryPreferenceStore())
        val model = ReaderSettingsViewModel(store, members(offline = true), base)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }

        model.onAction(ReaderSettingsAction.Spoilers(SpoilerMode.NEVER))

        assertEquals(SpoilerMode.READING, model.uiState.value.spoilers)
        assertEquals(1, sent.size)
        assertEquals(true, model.uiState.value.spoilerError?.isConnectionFailure)

        model.onAction(ReaderSettingsAction.RetrySpoilers)

        assertEquals(listOf(SpoilerMode.NEVER, SpoilerMode.NEVER), sent.map { it.spoilers })
    }

    @Test
    fun aSpoilerSettingThatCouldNotBeReadSaysWhyUntilARetryReadsIt() = runTest {
        reading = false

        val model = ReaderSettingsViewModel(ReaderPreferences(InMemoryPreferenceStore()), members(), base)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }

        assertNull(model.uiState.value.spoilers)
        assertEquals(true, model.uiState.value.spoilerError?.isConnectionFailure)

        reading = true
        model.onAction(ReaderSettingsAction.RetrySpoilers)

        assertEquals(SpoilerMode.READING, model.uiState.value.spoilers)
        assertNull(model.uiState.value.spoilerError)
    }

    @Test
    fun undoRestoresTheExactReaderPreferencesIncludingIndependentDiscussionChoices() = runTest {
        val store = ReaderPreferences(InMemoryPreferenceStore())
        val before = ReaderSettings(fontSize = 23, lineHeight = 2.1f, paragraphGap = 1.8f,
            font = ReaderFont.SERIF, justify = true, theme = ReaderTheme.OLED, keepScreenOn = false,
            fullscreen = false, margin = 32, inTextComments = false, inTextReactions = true, inTextQuotes = false)
        store.set(before)

        val model = ReaderSettingsViewModel(store, members(), base)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }

        model.onAction(ReaderSettingsAction.Reset)
        assertEquals(ReaderSettings.DEFAULT, store.settings())

        val id = requireNotNull(model.uiState.value.resetId)
        model.onAction(ReaderSettingsAction.ResolveReset(id, undo = true))

        assertEquals(before, store.settings())
        assertNull(model.uiState.value.resetId)
    }

    @Test
    fun undoDeliveredAfterANewPaperSelectionKeepsTheNewChoice() = runTest {
        val store = ReaderPreferences(InMemoryPreferenceStore())
        store.update { it.copy(margin = 38) }

        val model = ReaderSettingsViewModel(store, members(), base)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        model.onAction(ReaderSettingsAction.Reset)

        val id = requireNotNull(model.uiState.value.resetId)

        store.update { it.copy(theme = ReaderTheme.SEPIA) }
        model.onAction(ReaderSettingsAction.ResolveReset(id, undo = true))

        assertEquals(ReaderSettings(theme = ReaderTheme.SEPIA), store.settings())
    }
}
