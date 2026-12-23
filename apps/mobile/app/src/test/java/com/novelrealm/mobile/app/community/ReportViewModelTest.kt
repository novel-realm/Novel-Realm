package com.novelrealm.mobile.app.community

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.ReportReceipt
import com.novelrealm.mobile.core.data.publication.ReportReceipts
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.designsystem.report.NrReportSubject
import com.novelrealm.mobile.core.designsystem.report.NrReportReason
import com.novelrealm.mobile.core.designsystem.report.reasons
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.block.BlockPrompt
import java.io.IOException
import com.novelrealm.mobile.core.ui.report.toApiReason
import com.novelrealm.client.model.Target as ReportKind
import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.SocialActorResponse
import com.novelrealm.mobile.core.ui.report.ReportTarget
import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.account.MEMBER_ID
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import java.net.HttpURLConnection.HTTP_CONFLICT
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReportViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val api = MemberApiFixture()
    private val handle = SavedStateHandle()

    private val author = SocialActorResponse(avatarUrl = null, id = MEMBER_ID, pseudo = "Reader")

    private fun sheet() = ReportViewModel(handle, api.relationships).also {
        if (it.uiState.value.target == null) it.onAction(
            ReportAction.Open(ReportTarget(ReportKind.MEMBER, MEMBER_ID, MEMBER_ID, "Reader")))
    }

    private fun sent(): ReportViewModel {
        val report = sheet()
        report.onAction(ReportAction.Send(ReportReason.SPAM))

        return report
    }

    @Test
    fun receiptsAreOrderedAndDoNotCrossSessions() {
        val receipts = ReportReceipts()
        val owner = receipts.session
        val first = ReportReceipt(ReportKind.POST, 1, author)
        val second = first.copy(id = 2)

        receipts.offer(owner, first)
        receipts.offer(owner, second)

        assertFalse(receipts.take(second))
        assertTrue(receipts.take(first))
        assertEquals(listOf(second), receipts.entries.value)

        receipts.onSessionEnded()
        receipts.offer(owner, first)
        assertTrue(receipts.entries.value.isEmpty())
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun aMuteAndABlockAreOfferedOnlyOnAMemberStillThereAndNotBlockedYet() = runTest(main.dispatcher) {
        val publications = SocialPublicationRepository(unusedApi(), unusedApi(), unusedApi(), unusedApi(), unusedApi())
        val receipts = publications.reportReceipts
        val report = ReportViewModel(handle, api.relationships, publications)
        backgroundScope.launch { report.watchReceipts() }

        receipts.offer(receipts.session, ReportReceipt(ReportKind.POST, 1, author.copy(deleted = true)))
        runCurrent()

        assertTrue(report.uiState.value.sent)
        assertEquals(false, report.uiState.value.target?.restrictable)
        assertEquals(false, ReportViewModel(handle, api.relationships).uiState.value.target?.restrictable)

        report.onAction(ReportAction.Done)
        receipts.offer(receipts.session, ReportReceipt(ReportKind.REPLY, 2, author))
        runCurrent()

        assertEquals(true, report.uiState.value.target?.restrictable)
        assertFalse(ReportTarget(ReportKind.MEMBER, MEMBER_ID, MEMBER_ID, "Reader", blocked = true).restrictable)
    }

    @Test
    fun onlyPublicContentAllowsSpoilersAndOnlyMembersAllowImpersonation() {
        val standard = listOf(NrReportReason.HARASSMENT, NrReportReason.INAPPROPRIATE, NrReportReason.SPAM,
            NrReportReason.OTHER)

        assertEquals(standard, NrReportSubject.Private.reasons())
        assertEquals(listOf(NrReportReason.IMPERSONATION) + standard, NrReportSubject.Member.reasons())
        assertEquals(listOf(NrReportReason.SPOILER) + standard, NrReportSubject.Content.reasons())
        NrReportReason.entries.forEach { assertEquals(it.name, it.toApiReason().name) }
    }

    @Test
    fun theTargetAndAcknowledgementSurviveRecreation() {
        sheet()

        val restored = sheet()

        assertEquals(MEMBER_ID, restored.uiState.value.target?.id)
        restored.onAction(ReportAction.Send(ReportReason.SPAM))

        val acknowledgement = sheet()
        assertTrue(acknowledgement.uiState.value.sent)
        assertEquals("", acknowledgement.uiState.value.reason)

        acknowledgement.onAction(ReportAction.Done)
        assertFalse(sheet().uiState.value.sent)
        assertFalse(api.blocked)
        assertFalse(api.muted)
    }

    @Test
    fun anEarlierReportStillWaitingIsExplainedAndNeverShownAsSent() {
        api.reportFailure = refusal(HTTP_CONFLICT, "ALREADY_REPORTED")

        val report = sent().uiState.value

        assertFalse(report.sent)
        assertFalse(report.busy)
        assertEquals(UiText.Resource(R.string.error_api_already_reported), report.error)
        assertFalse(sheet().uiState.value.sent)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun aReportedCommentOrReviewIsAnnouncedToTheScreensThatShowIt() = runTest(main.dispatcher) {
        val publications = SocialPublicationRepository(unusedApi(), unusedApi(), unusedApi(), unusedApi(), unusedApi())
        val comments = mutableListOf<Long>()
        val changes = mutableListOf<PostChange>()
        backgroundScope.launch { api.relationships.reportedComments.collect { comments += it } }
        backgroundScope.launch { publications.changes.collect { changes += it } }
        runCurrent()

        val report = ReportViewModel(handle, api.relationships, publications)

        for ((id, kind) in listOf(1L to ReportKind.CHAPTER_COMMENT, 2L to ReportKind.PASSAGE_COMMENT,
            3L to ReportKind.REVIEW)) {
            report.onAction(ReportAction.Open(ReportTarget(kind, id, MEMBER_ID, "Reader")))
            report.onAction(ReportAction.Send(ReportReason.SPAM))
            report.onAction(ReportAction.Done)
        }

        runCurrent()

        assertEquals(listOf(1L, 2L), comments)
        assertEquals(listOf<PostChange>(PostChange.ReviewReported(3L)), changes)
    }

    @Test
    fun aRefusedReportOfACommentLeavesItWhereItIs() = runTest(main.dispatcher) {
        val comments = mutableListOf<Long>()
        backgroundScope.launch { api.relationships.reportedComments.collect { comments += it } }
        api.reportFailure = IOException("offline")

        val report = ReportViewModel(handle, api.relationships)
        report.onAction(ReportAction.Open(ReportTarget(ReportKind.CHAPTER_COMMENT, 1L, MEMBER_ID, "Reader")))
        report.onAction(ReportAction.Send(ReportReason.SPAM))

        assertFalse(report.uiState.value.sent)
        assertTrue(comments.isEmpty())
    }

    @Test
    fun mutingAfterAReportDoesNotBlockTheMember() {
        val report = sent()

        report.onAction(ReportAction.Mute)

        assertTrue(report.uiState.value.finished)
        assertTrue(api.muted)
        assertFalse(api.blocked)
    }

    @Test
    fun aRefusedBlockIsSaidInItsConfirmationAndNotInTheSheetBehindIt() {
        val report = sent()
        api.muteFailure = IOException("offline")
        report.onAction(ReportAction.Mute)
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), report.uiState.value.error)

        report.onAction(ReportAction.AskBlock(open = true))
        assertEquals(BlockPrompt(MEMBER_ID, "Reader"), report.uiState.value.blocking)
        assertEquals(null, report.uiState.value.error)

        api.blockFailure = IOException("offline")
        report.onAction(ReportAction.Block)
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), report.uiState.value.blocking?.error)
        assertEquals(null, report.uiState.value.error)

        report.onAction(ReportAction.AskBlock(open = false))
        assertEquals(null, report.uiState.value.blocking)
        assertFalse(report.uiState.value.finished)
    }

    @Test
    fun onlyASeparateActionAfterSuccessBlocksTheMember() {
        sheet().onAction(ReportAction.Block)
        assertFalse(api.blocked)

        val report = sent()
        assertFalse(api.blocked)
        report.onAction(ReportAction.Block)

        assertTrue(api.blocked)
        assertFalse(api.muted)
        assertTrue(report.uiState.value.finished)
    }
}
