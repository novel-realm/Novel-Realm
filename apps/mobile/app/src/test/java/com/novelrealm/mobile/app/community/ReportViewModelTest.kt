package com.novelrealm.mobile.feature.profile.report

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.account.MEMBER_ID
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReportMemberViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val api = MemberApiFixture()
    private val handle = SavedStateHandle()

    private fun sheet() = ReportMemberViewModel(MEMBER_ID, handle, api.relationships)

    private fun sent(): ReportMemberViewModel {
        val report = sheet()
        report.onAction(ReportMemberAction.Edit("Spam"))
        report.onAction(ReportMemberAction.Send)

        return report
    }

    @Test
    fun theDraftSurvivesRecreationUntilTheReportSucceeds() {
        sheet().onAction(ReportMemberAction.Edit("Spam"))

        val restored = sheet()

        assertEquals("Spam", restored.uiState.value.reason)
        restored.onAction(ReportMemberAction.Send)

        val acknowledgement = sheet()
        assertTrue(acknowledgement.uiState.value.sent)
        assertEquals("", acknowledgement.uiState.value.reason)

        acknowledgement.onAction(ReportMemberAction.Done)
        assertFalse(sheet().uiState.value.sent)
        assertFalse(api.blocked)
        assertFalse(api.muted)
    }

    @Test
    fun mutingAfterAReportDoesNotBlockTheMember() {
        val report = sent()

        report.onAction(ReportMemberAction.Mute)

        assertTrue(report.uiState.value.finished)
        assertTrue(api.muted)
        assertFalse(api.blocked)
    }

    @Test
    fun onlyASeparateActionAfterSuccessBlocksTheMember() {
        sheet().onAction(ReportMemberAction.Block)
        assertFalse(api.blocked)

        val report = sent()
        assertFalse(api.blocked)
        report.onAction(ReportMemberAction.Block)

        assertTrue(api.blocked)
        assertFalse(api.muted)
        assertTrue(report.uiState.value.finished)
    }
}
