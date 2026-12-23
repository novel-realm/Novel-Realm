package com.novelrealm.mobile.feature.settings.sync

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.synccover.CoverTransfer
import com.novelrealm.mobile.core.data.synccover.CustomCovers
import com.novelrealm.mobile.core.data.synccover.FakeCoverApi
import com.novelrealm.mobile.core.data.syncrun.FakeSyncServer
import com.novelrealm.mobile.core.data.syncrun.SyncDevice
import com.novelrealm.mobile.core.data.syncschedule.RecordedSyncWork
import com.novelrealm.mobile.core.data.syncschedule.SyncHooks
import com.novelrealm.mobile.core.data.syncschedule.SyncScheduler
import com.novelrealm.mobile.core.data.syncstatus.SyncStatusRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val NOTES_LIMIT = 5

class SyncLineViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val covers = CustomCovers(CoverCache { Files.createTempDirectory("covers").toFile() })

    private fun TestScope.modelOf(phone: SyncDevice) = SyncLineViewModel(SyncStatusRepository(
        phone.fixture.handler, phone.loop,
        SyncScheduler(RecordedSyncWork(), phone.loop, phone.fixture.handler, backgroundScope, object : SyncHooks {}),
        CoverTransfer(FakeCoverApi(), covers, phone.fixture.handler, coroutineContext)))

    private suspend fun SyncDevice.note(text: String) {
        NovelRepository(fixture.handler).update(NovelUpdate(novelRow().id) { notes = text })
        sync()
    }

    @Test
    fun aRefusedNovelIsNamedWithTheReasonUntilTheServerTakesIt() = runTest {
        val phone = SyncDevice.open(FakeSyncServer().apply { notesLimit = NOTES_LIMIT })
        val model = modelOf(phone)
        val novel = phone.addNovel()

        phone.note("too long")

        assertEquals(listOf(SyncRefusalLine(UiText.Raw("River"),
            UiText.Resource(R.string.error_api_sync_notes_too_long), novel.id)),
            model.uiState.first { it.refusals.isNotEmpty() }.refusals)

        phone.note("short")

        assertEquals(0L, model.uiState.first { it.visible && it.refusals.isEmpty() }.pending)
    }

    @Test
    fun aSettingRefusedForAnUnknownReasonShowsTheWordsOfTheServer() = runTest {
        val phone = SyncDevice.open(FakeSyncServer())
        phone.fixture.handler.write {
            database.sync_rejectionQueries.upsert("preference", "reader.font", "No such font.", false, 1, 0)
        }

        val line = modelOf(phone).uiState.first { it.refusals.isNotEmpty() }.refusals.single()

        assertEquals(SyncRefusalLine(UiText.Resource(R.string.settings_sync_refused_setting_label),
            UiText.Raw("No such font."), null), line)
    }
}
